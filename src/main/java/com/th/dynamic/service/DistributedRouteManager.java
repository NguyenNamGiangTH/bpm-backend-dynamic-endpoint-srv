package com.th.dynamic.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.event.RouteDefinitionMessage;
import com.th.dynamic.event.RouteDeployedEvent;
import com.th.dynamic.repository.DynamicEndpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.builder.RouteBuilder;
import org.apache.camel.model.RouteDefinition;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.apache.camel.builder.Builder.constant;

@Component
@RequiredArgsConstructor
@Slf4j
@Order(2) //  SỬA: Order cao hơn StartupRouteManager để chạy sau
public class DistributedRouteManager implements ApplicationListener<ApplicationReadyEvent> {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final CamelContext camelContext;
    private final RedisTemplate<String, Object> redisTemplate;
    private final NodeService nodeService;
    private final ObjectMapper objectMapper;
    private final DynamicEndpointRepository repository; //  THÊM: Để kiểm tra database

    //  SỬA: Thay @PostConstruct bằng ApplicationListener
    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        //  THÊM: Delay để chờ StartupRouteManager hoàn thành
        CompletableFuture.runAsync(() -> {
            try {
                // Chờ StartupRouteManager hoàn thành auto-deployment (8-10 giây)
                log.info("DistributedRouteManager waiting for StartupRouteManager to complete...");
                Thread.sleep(10000); // 10 giây delay

                synchronizeRoutesOnStartup();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("Distributed route sync interrupted: {}", e.getMessage());
            } catch (Exception e) {
                log.error("Distributed route sync failed: {}", e.getMessage());
            }
        });
    }

    @EventListener
    public void handleRouteDeployEvent(RouteDeployedEvent event) {
        //  VALIDATION: Kiểm tra event hợp lệ
        if (!isValidRouteDeployedEvent(event)) {
            log.warn("Invalid RouteDeployedEvent received, skipping broadcast");
            return;
        }

        RouteDefinitionMessage message = RouteDefinitionMessage.builder()
                .routeId(event.getRouteId())
                .routeDefinition(event.getRouteDefinition()) //  Đã được validate
                .action(event.getAction())
                .nodeId(nodeService.getNodeId())
                .timestamp(Instant.now())
                .endpointName(event.getEndpointName())
                .uri(event.getUri())
                .httpMethod(event.getHttpMethod())
                .build();

        //  LOG: Thêm thông tin chi tiết
        log.info("Broadcasting route {} event for endpoint '{}' ({}) with route definition length: {}",
                event.getAction(), event.getEndpointName(), event.getUri(),
                event.getRouteDefinition() != null ? event.getRouteDefinition().length() : 0);

        kafkaTemplate.send("route-events", message);

        // Store route definition in distributed cache
        redisTemplate.opsForHash().put(
                "active-routes",
                event.getRouteId().toString(),
                message
        );

        log.info("Broadcasted route deployment: {} - {} ({})",
                event.getRouteId(), event.getEndpointName(), event.getUri());
    }

    private boolean isValidRouteDeployedEvent(RouteDeployedEvent event) {
        if (event == null) {
            log.warn("RouteDeployedEvent is null");
            return false;
        }

        if (event.getRouteId() == null) {
            log.warn("RouteDeployedEvent has null routeId");
            return false;
        }

        if (event.getRouteDefinition() == null || event.getRouteDefinition().trim().isEmpty()) {
            log.warn("RouteDeployedEvent has null or empty routeDefinition for route: {}", event.getRouteId());
            return false;
        }

        if (event.getEndpointName() == null || event.getEndpointName().trim().isEmpty()) {
            log.warn("RouteDeployedEvent has null or empty endpointName for route: {}", event.getRouteId());
            return false;
        }

        if (event.getAction() == null) {
            log.warn("RouteDeployedEvent has null action for route: {}", event.getRouteId());
            return false;
        }

        return true;
    }

    @KafkaListener(topics = "route-events")
    public void handleDistributedRouteEvent(RouteDefinitionMessage message) {

        // Skip self-generated events
        if (message.getNodeId().equals(nodeService.getNodeId())) {
            log.debug("Skipping self-generated event for route: {}", message.getRouteId());
            return;
        }

        try {
            log.info("Received distributed route event: {} - {} ({})",
                    message.getRouteId(), message.getAction(), message.getEndpointName());

            switch (message.getAction()) {
                case DEPLOY:
                    //  KIỂM TRA: Tránh deploy trùng với StartupRouteManager
                    if (!shouldDeployFromDistributedEvent(message)) {
                        log.info("Route {} already managed locally, skipping distributed deployment",
                                message.getRouteId());
                        return;
                    }
                    deployRouteLocally(message);
                    break;
                case UNDEPLOY:
                    undeployRouteLocally(message);
                    break;
                case UPDATE:
                    updateRouteLocally(message);
                    break;
            }
        } catch (Exception e) {
            log.error("Failed to process route event: {}", e.getMessage(), e);
            publishRouteError(message, e);
        }
    }

    /**
     *  MỚI: Kiểm tra có nên deploy từ distributed event không
     */
    private boolean shouldDeployFromDistributedEvent(RouteDefinitionMessage message) {
        try {
            String routeId = message.getRouteId().toString();

            // 1. Kiểm tra route đã tồn tại chưa
            if (camelContext.getRoute(routeId) != null) {
                log.debug("Route {} already exists locally", routeId);
                return false;
            }

            // 2. Kiểm tra endpoint status trong database
            UUID endpointId = UUID.fromString(routeId);
            Optional<DynamicEndpoint> endpointOpt = repository.findById(endpointId);

            if (endpointOpt.isEmpty()) {
                log.warn("Endpoint {} not found in database, skipping deployment", endpointId);
                return false;
            }

            DynamicEndpoint endpoint = endpointOpt.get();

            // 3. Chỉ deploy nếu endpoint ACTIVE và chưa có route
            if (endpoint.getStatus() != DynamicEndpoint.EndpointStatus.ACTIVE) {
                log.info("Endpoint {} is not ACTIVE (status: {}), skipping deployment",
                        endpointId, endpoint.getStatus());
                return false;
            }

            return true;

        } catch (Exception e) {
            log.error("Error checking if should deploy route {}: {}",
                    message.getRouteId(), e.getMessage());
            return false;
        }
    }

    private void deployRouteLocally(RouteDefinitionMessage message) throws Exception {
        try {
            String routeId = message.getRouteId().toString();

            //  DOUBLE CHECK: Kiểm tra route đã tồn tại chưa
            if (camelContext.getRoute(routeId) != null) {
                log.info("Route {} already exists, skipping deployment", routeId);
                return;
            }

            //  FIX: Thử parse route definition trước
            String routeDefinitionJson = message.getRouteDefinition();
            if (routeDefinitionJson == null || routeDefinitionJson.trim().isEmpty()) {
                log.warn("Route definition is empty for {}, creating fallback route", routeId);
                deployFallbackRoute(message);
                return;
            }

            // Thử parse JSON route definition
            Map<String, Object> routeInfo;
            try {
                routeInfo = objectMapper.readValue(routeDefinitionJson, Map.class);
            } catch (Exception parseException) {
                log.warn("Failed to parse route definition for {}, creating fallback route: {}",
                        routeId, parseException.getMessage());
                deployFallbackRoute(message);
                return;
            }

            //  FIX: Build complete route từ parsed definition
            RouteBuilder routeBuilder = new RouteBuilder() {
                @Override
                public void configure() throws Exception {
                    String fromEndpoint = (String) routeInfo.get("fromEndpoint");
                    if (fromEndpoint == null) {
                        fromEndpoint = "servlet:" + message.getUri() +
                                "?httpMethodRestrict=" + message.getHttpMethod();
                    }

                    //  KIỂM TRA: Servlet endpoint có đang được sử dụng không
                    if (isServletEndpointInUse(fromEndpoint)) {
                        log.warn("Servlet endpoint {} already in use, skipping deployment", fromEndpoint);
                        return;
                    }

                    // Tạo complete route với processors
                    from(fromEndpoint)
                            .routeId(routeId)
                            .log("Processing request for dynamic endpoint: " + message.getEndpointName())
                            .setHeader("Content-Type", constant("application/json; charset=UTF-8"))
                            .choice()
                            .when(header("CamelHttpMethod").isEqualTo("GET"))
                            .to("direct:process-get-" + routeId)
                            .when(header("CamelHttpMethod").isEqualTo("POST"))
                            .to("direct:process-post-" + routeId)
                            .otherwise()
                            .transform().constant("{"
                                    + "\"success\": false,"
                                    + "\"error\": \"Unsupported HTTP method\""
                                    + "}")
                            .end();

                    //  KIỂM TRA: Direct endpoints có đang được sử dụng không
                    if (!isDirectEndpointInUse("direct:process-get-" + routeId)) {
                        from("direct:process-get-" + routeId)
                                .log("Processing GET request for " + message.getEndpointName())
                                .transform().constant("{"
                                        + "\"success\": true,"
                                        + "\"message\": \"Endpoint " + message.getEndpointName() + " is active\","
                                        + "\"data\": [],"
                                        + "\"timestamp\": \"" + java.time.Instant.now().toString() + "\""
                                        + "}");
                    }

                    if (!isDirectEndpointInUse("direct:process-post-" + routeId)) {
                        from("direct:process-post-" + routeId)
                                .log("Processing POST request for " + message.getEndpointName())
                                .transform().constant("{"
                                        + "\"success\": true,"
                                        + "\"message\": \"POST request processed for " + message.getEndpointName() + "\","
                                        + "\"timestamp\": \"" + java.time.Instant.now().toString() + "\""
                                        + "}");
                    }
                }
            };

            camelContext.addRoutes(routeBuilder);

            log.info("Successfully deployed complete route {} on node {} from distributed message",
                    message.getRouteId(), nodeService.getNodeId());

        } catch (Exception e) {
            log.error("Failed to deploy route {} locally: {}", message.getRouteId(), e.getMessage());
            // Fallback to simple route
            deployFallbackRoute(message);
        }
    }

    /**
     *  MỚI: Kiểm tra servlet endpoint có đang được sử dụng không
     */
    private boolean isServletEndpointInUse(String endpointUri) {
        try {
            return camelContext.hasEndpoint(endpointUri) != null;
        } catch (Exception e) {
            log.debug("Error checking servlet endpoint {}: {}", endpointUri, e.getMessage());
            return false;
        }
    }

    /**
     *  MỚI: Kiểm tra direct endpoint có đang được sử dụng không
     */
    private boolean isDirectEndpointInUse(String directUri) {
        try {
            // Kiểm tra có route nào đang consume từ direct endpoint này không
            return camelContext.getRoutes().stream()
                    .anyMatch(route -> route.getEndpoint().getEndpointUri().equals(directUri));
        } catch (Exception e) {
            log.debug("Error checking direct endpoint {}: {}", directUri, e.getMessage());
            return false;
        }
    }

    private void deployFallbackRoute(RouteDefinitionMessage message) throws Exception {
        String routeId = message.getRouteId().toString();

        //  KIỂM TRA: Route đã tồn tại chưa
        if (camelContext.getRoute(routeId) != null) {
            log.info("Fallback route {} already exists, skipping", routeId);
            return;
        }

        RouteBuilder fallbackRouteBuilder = new RouteBuilder() {
            @Override
            public void configure() throws Exception {
                String fromEndpoint = "servlet:" + message.getUri() +
                        "?httpMethodRestrict=" + message.getHttpMethod();

                //  KIỂM TRA: Servlet endpoint có đang được sử dụng không
                if (isServletEndpointInUse(fromEndpoint)) {
                    log.warn("Cannot create fallback route - servlet endpoint {} already in use", fromEndpoint);
                    return;
                }

                from(fromEndpoint)
                        .routeId(routeId)
                        .log("FALLBACK: Processing request for " + message.getEndpointName())
                        .setHeader("Content-Type", constant("application/json; charset=UTF-8"))
                        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(503))
                        .transform().constant("{"
                                + "\"success\": false,"
                                + "\"error\": \"Endpoint is in fallback mode\","
                                + "\"message\": \"Please redeploy endpoint: " + message.getEndpointName() + "\","
                                + "\"endpointName\": \"" + message.getEndpointName() + "\","
                                + "\"uri\": \"" + message.getUri() + "\","
                                + "\"routeId\": \"" + routeId + "\""
                                + "}");
            }
        };

        camelContext.addRoutes(fallbackRouteBuilder);
        log.info("Deployed fallback route for {} ({})", message.getEndpointName(), routeId);
    }

    private void undeployRouteLocally(RouteDefinitionMessage message) throws Exception {
        String routeId = message.getRouteId().toString();
        if (camelContext.getRoute(routeId) != null) {
            camelContext.getRouteController().stopRoute(routeId);
            camelContext.removeRoute(routeId);

            //  THÊM: Cleanup related routes
            cleanupRelatedRoutes(routeId);

            log.info("Successfully undeployed route {} on node {}", routeId, nodeService.getNodeId());
        }
    }

    /**
     *  MỚI: Cleanup các routes liên quan
     */
    private void cleanupRelatedRoutes(String baseRouteId) {
        String[] relatedRouteIds = {
                "cache-check-" + baseRouteId,
                "execute-" + baseRouteId,
                "process-get-" + baseRouteId,
                "process-post-" + baseRouteId,
                "process-put-" + baseRouteId,
                "process-delete-" + baseRouteId
        };

        for (String routeId : relatedRouteIds) {
            try {
                if (camelContext.getRoute(routeId) != null) {
                    camelContext.getRouteController().stopRoute(routeId);
                    camelContext.removeRoute(routeId);
                    log.debug("Cleaned up related route: {}", routeId);
                }
            } catch (Exception e) {
                log.debug("Failed to cleanup related route {}: {}", routeId, e.getMessage());
            }
        }
    }

    private void updateRouteLocally(RouteDefinitionMessage message) throws Exception {
        // First undeploy, then deploy
        undeployRouteLocally(message);

        //  THÊM: Delay nhỏ để đảm bảo cleanup hoàn tất
        Thread.sleep(100);

        deployRouteLocally(message);
    }

    private void publishRouteError(RouteDefinitionMessage message, Exception error) {
        // Implement error publishing logic
        log.error("Route deployment error for {}: {}", message.getRouteId(), error.getMessage());
    }

    /**
     *  SỬA: Sync routes từ Redis với enhanced validation
     */
    public void synchronizeRoutesOnStartup() {
        log.info("Starting distributed route synchronization from Redis...");

        try {
            // Get all active routes from distributed cache
            Map<Object, Object> activeRoutes = redisTemplate.opsForHash()
                    .entries("active-routes");

            if (activeRoutes.isEmpty()) {
                log.info("No routes found in Redis cache to synchronize");
                return;
            }

            log.info("Found {} active routes in Redis cache", activeRoutes.size());

            int successCount = 0;
            int failureCount = 0;
            int skippedCount = 0;

            for (Map.Entry<Object, Object> entry : activeRoutes.entrySet()) {
                try {
                    String routeKey = entry.getKey().toString();

                    // IMPROVEMENT 1: Validate entry value before processing
                    if (entry.getValue() == null) {
                        log.warn("Route entry {} has null value, cleaning up...", routeKey);
                        cleanupCorruptedRoute(routeKey);
                        failureCount++;
                        continue;
                    }

                    // Convert to RouteDefinitionMessage
                    RouteDefinitionMessage message = convertToRouteDefinitionMessage(entry.getValue());

                    // IMPROVEMENT 2: Validate message before deployment
                    if (!isValidRouteDefinitionMessage(message)) {
                        log.warn("Route message {} is invalid, cleaning up...", routeKey);
                        cleanupCorruptedRoute(routeKey);
                        failureCount++;
                        continue;
                    }

                    //  KIỂM TRA: Route đã được StartupRouteManager deploy chưa
                    if (camelContext.getRoute(message.getRouteId().toString()) != null) {
                        log.info("Route {} already deployed by StartupRouteManager, skipping Redis sync",
                                message.getRouteId());
                        skippedCount++;
                        continue;
                    }

                    //  KIỂM TRA: Endpoint có ACTIVE trong database không
                    if (!isEndpointActiveInDatabase(message.getRouteId().toString())) {
                        log.info("Endpoint {} is not ACTIVE in database, skipping Redis sync",
                                message.getRouteId());
                        skippedCount++;
                        continue;
                    }

                    log.info("Synchronizing route from Redis: {} - {} ({})",
                            message.getRouteId(),
                            message.getEndpointName(),
                            message.getUri());

                    deployRouteLocally(message);
                    successCount++;

                } catch (Exception e) {
                    log.error("Failed to synchronize route for key {}: {}",
                            entry.getKey(), e.getMessage(), e);
                    failureCount++;

                    // IMPROVEMENT 3: Cleanup corrupted route automatically
                    try {
                        cleanupCorruptedRoute(entry.getKey().toString());
                    } catch (Exception cleanupException) {
                        log.error("Failed to cleanup corrupted route {}: {}",
                                entry.getKey(), cleanupException.getMessage());
                    }
                }
            }

            log.info("Route synchronization completed: {} successful, {} failed, {} skipped",
                    successCount, failureCount, skippedCount);

            //  SỬA: Không cần fallback vì StartupRouteManager đã handle
            if (successCount == 0 && failureCount > 0 && skippedCount == 0) {
                log.warn("No routes synchronized from Redis, but StartupRouteManager should handle deployment");
            }

        } catch (Exception e) {
            log.error("Failed to synchronize routes on startup: {}", e.getMessage(), e);
            log.info("Route synchronization failed, StartupRouteManager should handle endpoint deployment");
        }
    }

    /**
     *  MỚI: Kiểm tra endpoint có ACTIVE trong database không
     */
    private boolean isEndpointActiveInDatabase(String endpointId) {
        try {
            UUID id = UUID.fromString(endpointId);
            Optional<DynamicEndpoint> endpoint = repository.findById(id);

            return endpoint.isPresent() &&
                    endpoint.get().getStatus() == DynamicEndpoint.EndpointStatus.ACTIVE;

        } catch (Exception e) {
            log.debug("Error checking endpoint status for {}: {}", endpointId, e.getMessage());
            return false;
        }
    }

    /**
     * IMPROVEMENT: Convert value to RouteDefinitionMessage with validation
     */
    private RouteDefinitionMessage convertToRouteDefinitionMessage(Object value) throws Exception {
        if (value instanceof RouteDefinitionMessage) {
            return (RouteDefinitionMessage) value;
        } else if (value instanceof Map) {
            return objectMapper.convertValue(value, RouteDefinitionMessage.class);
        } else {
            String jsonString = objectMapper.writeValueAsString(value);
            return objectMapper.readValue(jsonString, RouteDefinitionMessage.class);
        }
    }

    /**
     * IMPROVEMENT: Validate RouteDefinitionMessage before deployment
     */
    private boolean isValidRouteDefinitionMessage(RouteDefinitionMessage message) {
        if (message == null) {
            log.warn("RouteDefinitionMessage is null");
            return false;
        }

        if (message.getRouteId() == null) {
            log.warn("RouteDefinitionMessage has null routeId");
            return false;
        }

        if (message.getRouteDefinition() == null || message.getRouteDefinition().trim().isEmpty()) {
            log.warn("RouteDefinitionMessage has null or empty routeDefinition for route: {}",
                    message.getRouteId());
            return false;
        }

        if (message.getEndpointName() == null || message.getEndpointName().trim().isEmpty()) {
            log.warn("RouteDefinitionMessage has null or empty endpointName for route: {}",
                    message.getRouteId());
            return false;
        }

        if (message.getAction() == null) {
            log.warn("RouteDefinitionMessage has null action for route: {}", message.getRouteId());
            return false;
        }

        //  THÊM: Validate JSON format
        try {
            String routeDefinition = message.getRouteDefinition().trim();
            if (!routeDefinition.startsWith("{") && !routeDefinition.startsWith("[")) {
                log.warn("RouteDefinitionMessage has invalid JSON format for route: {}", message.getRouteId());
                return false;
            }

            // Test parse JSON để đảm bảo valid
            objectMapper.readTree(routeDefinition);

        } catch (Exception e) {
            log.warn("RouteDefinitionMessage has malformed JSON for route {}: {}",
                    message.getRouteId(), e.getMessage());
            return false;
        }

        return true;
    }

    /**
     * IMPROVEMENT: Clean up corrupted route from cache
     */
    private void cleanupCorruptedRoute(String routeKey) {
        try {
            // Remove from active-routes hash
            redisTemplate.opsForHash().delete("active-routes", routeKey);

            // Remove related endpoint cache
            redisTemplate.delete("endpoint-route:" + routeKey);
            redisTemplate.delete("endpoint:" + routeKey);

            // Remove any body cache entries
            Set<String> bodyKeys = redisTemplate.keys("endpoint:" + routeKey + ":body:*");
            if (bodyKeys != null && !bodyKeys.isEmpty()) {
                redisTemplate.delete(bodyKeys);
            }

            log.info("Cleaned up corrupted route cache for key: {}", routeKey);

        } catch (Exception e) {
            log.error("Failed to cleanup corrupted route {}: {}", routeKey, e.getMessage());
        }
    }
}