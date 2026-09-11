package com.th.dynamic.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.dto.CreateDynamicEndpointRequest;
import com.th.dynamic.dto.DynamicEndpointDto;
import com.th.dynamic.dto.TestEndpointRequest;
import com.th.dynamic.dto.TestEndpointResponse;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.event.RouteDefinitionMessage;
import com.th.dynamic.event.RouteDeployedEvent;
import com.th.dynamic.exception.EntityNotFoundException;
import com.th.dynamic.mapper.DynamicEndpointMapper;
import com.th.dynamic.repository.DynamicEndpointRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.CamelContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class DynamicEndpointService {

    private final DynamicEndpointRepository repository;
    private final DynamicEndpointMapper mapper;
    private final DatabaseConnectionService connectionService;
    private final CamelContext camelContext;
    private final DynamicRouteBuilder routeBuilder;
    private final RedisTemplate<String, Object> redisTemplate;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final NodeService nodeService;
    private final ObjectMapper objectMapper;

    public DynamicEndpointDto createEndpoint(CreateDynamicEndpointRequest request) {
        // Validate request
        validateEndpointRequest(request);

        // Check for conflicts
        if (repository.existsByUriAndHttpMethod(request.getUri(), request.getHttpMethod())) {
            throw new IllegalArgumentException(
                    String.format("Endpoint with URI '%s' and method '%s' already exists",
                            request.getUri(), request.getHttpMethod()));
        }

        // Create entity
        DynamicEndpoint entity = DynamicEndpoint.builder()
                .endpointName(request.getEndpointName())
                .uri(request.getUri())
                .httpMethod(request.getHttpMethod())
                .description(request.getDescription())
                .sqlQuery(request.getSqlQuery())
                .databaseConnectionId(request.getDatabaseConnectionId())
                .databaseSelectionStrategy(request.getDatabaseSelectionStrategy())
                .status(DynamicEndpoint.EndpointStatus.INACTIVE)
                .cacheEnabled(request.getCacheEnabled())
                .cacheDurationSeconds(request.getCacheDurationSeconds())
                .rateLimitEnabled(request.getRateLimitEnabled())
                .rateLimitRequestsPerMinute(request.getRateLimitRequestsPerMinute())
                .createdAt(LocalDateTime.now())
                .createdBy("admin") // TODO: Get from security context
                .version(1)
                .isLatest(true)
                .build();

        // Serialize complex fields
        try {
            if (request.getQueryParameters() != null) {
                entity.setQueryParameters(objectMapper.writeValueAsString(request.getQueryParameters()));
            }
            if (request.getPathParameters() != null) {
                entity.setPathParameters(objectMapper.writeValueAsString(request.getPathParameters()));
            }
            if (request.getRequestHeaders() != null) {
                entity.setRequestHeaders(objectMapper.writeValueAsString(request.getRequestHeaders()));
            }
            if (request.getDatabaseSelectionRule() != null) {
                entity.setDatabaseSelectionRule(objectMapper.writeValueAsString(request.getDatabaseSelectionRule()));
            }
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize endpoint configuration", e);
        }

        entity.setPreProcessor(request.getPreProcessor());
        entity.setPostProcessor(request.getPostProcessor());
        entity.setErrorHandler(request.getErrorHandler());
        entity.setRequestSchema(request.getRequestSchema());
        entity.setResponseSchema(request.getResponseSchema());

        DynamicEndpoint saved = repository.save(entity);

        log.info("Created dynamic endpoint: {} with ID: {}", saved.getEndpointName(), saved.getId());

        return mapper.toDto(saved);
    }

    @Transactional(readOnly = true)
    public Page<DynamicEndpointDto> getAllEndpoints(Pageable pageable, String status, String httpMethod) {
        Page<DynamicEndpoint> entities;

        if (status != null && httpMethod != null) {
            entities = repository.findByStatusAndHttpMethod(
                    DynamicEndpoint.EndpointStatus.valueOf(status.toUpperCase()),
                    DynamicEndpoint.HttpMethod.valueOf(httpMethod.toUpperCase()),
                    pageable
            );
        } else if (status != null) {
            entities = repository.findByStatus(
                    DynamicEndpoint.EndpointStatus.valueOf(status.toUpperCase()),
                    pageable
            );
        } else if (httpMethod != null) {
            entities = repository.findByHttpMethod(
                    DynamicEndpoint.HttpMethod.valueOf(httpMethod.toUpperCase()),
                    pageable
            );
        } else {
            entities = repository.findAll(pageable);
        }

        return entities.map(mapper::toDto);
    }

    @Transactional(readOnly = true)
    public DynamicEndpointDto getEndpointById(UUID id) {
        return repository.findById(id)
                .map(mapper::toDto)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));
    }

    public DynamicEndpointDto updateEndpoint(UUID id, CreateDynamicEndpointRequest request) {
        DynamicEndpoint existing = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        // Undeploy if currently active
        if (existing.getStatus() == DynamicEndpoint.EndpointStatus.ACTIVE) {
            undeployEndpoint(id);
        }

        // Update entity
        existing.setEndpointName(request.getEndpointName());
        existing.setUri(request.getUri());
        existing.setHttpMethod(request.getHttpMethod());
        existing.setDescription(request.getDescription());
        existing.setSqlQuery(request.getSqlQuery());
        existing.setDatabaseConnectionId(request.getDatabaseConnectionId());
        existing.setDatabaseSelectionStrategy(request.getDatabaseSelectionStrategy());
        existing.setCacheEnabled(request.getCacheEnabled());
        existing.setCacheDurationSeconds(request.getCacheDurationSeconds());
        existing.setRateLimitEnabled(request.getRateLimitEnabled());
        existing.setRateLimitRequestsPerMinute(request.getRateLimitRequestsPerMinute());
        existing.setUpdatedAt(LocalDateTime.now());

        try {
            if (request.getQueryParameters() != null) {
                existing.setQueryParameters(objectMapper.writeValueAsString(request.getQueryParameters()));
            }
            if (request.getPathParameters() != null) {
                existing.setPathParameters(objectMapper.writeValueAsString(request.getPathParameters()));
            }
            if (request.getRequestHeaders() != null) {
                existing.setRequestHeaders(objectMapper.writeValueAsString(request.getRequestHeaders()));
            }
            if (request.getDatabaseSelectionRule() != null) {
                existing.setDatabaseSelectionRule(objectMapper.writeValueAsString(request.getDatabaseSelectionRule()));
            }
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize endpoint configuration", e);
        }

        existing.setPreProcessor(request.getPreProcessor());
        existing.setPostProcessor(request.getPostProcessor());
        existing.setErrorHandler(request.getErrorHandler());
        existing.setRequestSchema(request.getRequestSchema());
        existing.setResponseSchema(request.getResponseSchema());

        DynamicEndpoint saved = repository.save(existing);

        // Invalidate cache
        invalidateEndpointCache(id);

        log.info("Updated dynamic endpoint: {}", id);

        return mapper.toDto(saved);
    }

    public void deleteEndpoint(UUID id) {
        DynamicEndpoint endpoint = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        // Undeploy if active
        if (endpoint.getStatus() == DynamicEndpoint.EndpointStatus.ACTIVE) {
            undeployEndpoint(id);
        }

        repository.deleteById(id);
        invalidateEndpointCache(id);

        log.info("Deleted dynamic endpoint: {}", id);
    }

    public String deployEndpoint(UUID id) {
        DynamicEndpoint endpoint = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        try {
            // Update status to DEPLOYING
            endpoint.setStatus(DynamicEndpoint.EndpointStatus.DEPLOYING);
            repository.save(endpoint);

            // Build and deploy route - ✅ SỬA: Nhận RouteDefinitionInfo
            log.info("Building route for endpoint: {} with URI: {}", endpoint.getEndpointName(), endpoint.getUri());
            DynamicRouteBuilder.RouteDefinitionInfo routeInfo = routeBuilder.buildAndDeployRoute(endpoint);
            String routeId = routeInfo.getRouteId();
            String routeDefinitionJson = routeInfo.getRouteDefinitionJson();

            log.info("Route created with ID: {}, checking if running...", routeId);

            // Kiểm tra route có tồn tại không
            if (camelContext.getRoute(routeId) != null) {
                log.info("Route {} exists and status: {}", routeId,
                        camelContext.getRouteController().getRouteStatus(routeId));
            } else {
                log.error("Route {} was not created successfully", routeId);
                throw new RuntimeException("Route deployment failed - route not found in CamelContext");
            }

            // ✅ THÊM: Update entity với route definition
            endpoint.setRouteDefinition(routeDefinitionJson);
            endpoint.setStatus(DynamicEndpoint.EndpointStatus.ACTIVE);
            endpoint.setUpdatedAt(LocalDateTime.now());
            repository.save(endpoint);

            log.info("Updated endpoint {} with route definition (length: {} chars)",
                    id, routeDefinitionJson.length());

            // Cache the route info
            cacheEndpointRoute(id, routeId);

            // ✅ SỬA: Publish deployment event với route definition đã được set
            publishDeploymentEvent(endpoint, RouteDeployedEvent.RouteAction.DEPLOY);

            log.info("Successfully deployed endpoint: {} with route ID: {}", id, routeId);
            return routeId;

        } catch (Exception e) {
            log.error("Failed to deploy endpoint: {}", id, e);
            endpoint.setStatus(DynamicEndpoint.EndpointStatus.ERROR);
            endpoint.setUpdatedAt(LocalDateTime.now());
            repository.save(endpoint);
            throw new RuntimeException("Failed to deploy endpoint: " + e.getMessage(), e);
        }
    }

    public void undeployEndpoint(UUID id) {
        DynamicEndpoint endpoint = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        try {
            String routeId = id.toString();

            // Stop and remove route
            if (camelContext.getRoute(routeId) != null) {
                camelContext.getRouteController().stopRoute(routeId);
                camelContext.removeRoute(routeId);
            }

            // Update status
            endpoint.setStatus(DynamicEndpoint.EndpointStatus.INACTIVE);
            repository.save(endpoint);

            // Remove from cache
            removeEndpointCache(id);

            // Publish undeployment event
            publishDeploymentEvent(endpoint, RouteDeployedEvent.RouteAction.UNDEPLOY);

            log.info("Successfully undeployed endpoint: {}", id);

        } catch (Exception e) {
            log.error("Failed to undeploy endpoint: {}", id, e);
            throw new RuntimeException("Failed to undeploy endpoint: " + e.getMessage(), e);
        }
    }

    public TestEndpointResponse testEndpoint(UUID id, TestEndpointRequest testRequest) {
        DynamicEndpoint endpoint = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        long startTime = System.currentTimeMillis();

        try {
            // Create a test route if not deployed
            String testRouteId = "test-" + id;

            if (camelContext.getRoute(testRouteId) == null) {
                routeBuilder.buildTestRoute(endpoint, testRouteId);
            }

            // Execute test request
            Object result = routeBuilder.executeTestRequest(endpoint, testRequest);

            long responseTime = System.currentTimeMillis() - startTime;

            return TestEndpointResponse.builder()
                    .success(true)
                    .data(result)
                    .statusCode(200)
                    .responseTimeMs(responseTime)
                    .testedAt(LocalDateTime.now())
                    .message("Test executed successfully")
                    .build();

        } catch (Exception e) {
            long responseTime = System.currentTimeMillis() - startTime;

            return TestEndpointResponse.builder()
                    .success(false)
                    .statusCode(500)
                    .responseTimeMs(responseTime)
                    .testedAt(LocalDateTime.now())
                    .message("Test failed: " + e.getMessage())
                    .build();
        }
    }

    @Transactional(readOnly = true)
    public String getEndpointStatus(UUID id) {
        DynamicEndpoint endpoint = repository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Dynamic endpoint not found"));

        return endpoint.getStatus().name();
    }

    @Transactional(readOnly = true)
    public List<DynamicEndpointDto> getActiveEndpoints() {
        return repository.findByStatus(DynamicEndpoint.EndpointStatus.ACTIVE)
                .stream()
                .map(mapper::toDto)
                .collect(Collectors.toList());
    }

    public List<String> bulkDeployEndpoints(List<UUID> endpointIds) {
        List<CompletableFuture<String>> futures = endpointIds.stream()
                .map(id -> CompletableFuture.supplyAsync(() -> deployEndpoint(id)))
                .collect(Collectors.toList());

        return futures.stream()
                .map(CompletableFuture::join)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<DynamicEndpointDto> getEndpointsByDatabaseConnection(UUID connectionId) {
        return repository.findByDatabaseConnectionId(connectionId)
                .stream()
                .map(mapper::toDto)
                .collect(Collectors.toList());
    }

    public boolean validateEndpointConfiguration(CreateDynamicEndpointRequest request) {
        try {
            validateEndpointRequest(request);

            // Validate database connection if specified
            if (request.getDatabaseConnectionId() != null) {
                connectionService.getConnectionById(request.getDatabaseConnectionId());
            }

            // Validate SQL query syntax (basic validation)
            if (request.getSqlQuery() != null) {
                validateSqlQuery(request.getSqlQuery());
            }

            return true;
        } catch (Exception e) {
            log.warn("Endpoint configuration validation failed: {}", e.getMessage());
            return false;
        }
    }

    // Private helper methods
    private void validateEndpointRequest(CreateDynamicEndpointRequest request) {
        if (request.getUri() == null || !request.getUri().startsWith("/")) {
            throw new IllegalArgumentException("URI must start with '/'");
        }

        if (request.getHttpMethod() == null) {
            throw new IllegalArgumentException("HTTP method is required");
        }

        // Validate SQL query for GET/POST with database operations
        if (request.getDatabaseConnectionId() != null &&
                (request.getSqlQuery() == null || request.getSqlQuery().trim().isEmpty())) {
            throw new IllegalArgumentException("SQL query is required when database connection is specified");
        }
    }

    private void validateSqlQuery(String sqlQuery) {
        String trimmed = sqlQuery.trim().toUpperCase();
        if (!trimmed.startsWith("SELECT") && !trimmed.startsWith("INSERT") &&
                !trimmed.startsWith("UPDATE") && !trimmed.startsWith("DELETE") &&
                !trimmed.startsWith("WITH")) {
            throw new IllegalArgumentException("Invalid SQL query format");
        }
    }

    private void invalidateEndpointCache(UUID id) {
        String cacheKey = "endpoint:" + id;
        redisTemplate.delete(cacheKey);
    }

    private void cacheEndpointRoute(UUID id, String routeId) {
        String cacheKey = "endpoint-route:" + id;
        redisTemplate.opsForValue().set(cacheKey, routeId, Duration.ofHours(24));
    }

    private void removeEndpointCache(UUID id) {
        String routeCacheKey = "endpoint-route:" + id;
        String endpointCacheKey = "endpoint:" + id;
        redisTemplate.delete(routeCacheKey);
        redisTemplate.delete(endpointCacheKey);
    }

    private void publishDeploymentEvent(DynamicEndpoint endpoint, RouteDeployedEvent.RouteAction action) {
        // ✅ KIỂM TRA: Đảm bảo route definition không null
        String routeDefinition = endpoint.getRouteDefinition();
        if (routeDefinition == null || routeDefinition.trim().isEmpty()) {
            log.warn("Route definition is null or empty for endpoint {}, using fallback", endpoint.getId());
            // Tạo fallback route definition
            routeDefinition = createFallbackRouteDefinition(endpoint);
        }

        RouteDeployedEvent event = RouteDeployedEvent.builder()
                .routeId(endpoint.getId())
                .routeDefinition(routeDefinition) // ✅ Đã đảm bảo không null
                .nodeId(nodeService.getNodeId())
                .timestamp(Instant.now())
                .action(action)
                .endpointName(endpoint.getEndpointName())
                .uri(endpoint.getUri())
                .httpMethod(endpoint.getHttpMethod().name())
                .build();

        log.info("Publishing deployment event for endpoint {} with route definition length: {}",
                endpoint.getId(), routeDefinition.length());

        eventPublisher.publishEvent(event);
    }

    private String createFallbackRouteDefinition(DynamicEndpoint endpoint) {
        try {
            Map<String, Object> fallbackDefinition = new HashMap<>();
            fallbackDefinition.put("routeId", endpoint.getId().toString());
            fallbackDefinition.put("endpointName", endpoint.getEndpointName());
            fallbackDefinition.put("uri", endpoint.getUri());
            fallbackDefinition.put("httpMethod", endpoint.getHttpMethod().name());
            fallbackDefinition.put("sqlQuery", endpoint.getSqlQuery());
            fallbackDefinition.put("databaseConnectionId", endpoint.getDatabaseConnectionId());
            fallbackDefinition.put("type", "fallback");
            fallbackDefinition.put("timestamp", Instant.now().toString());

            return objectMapper.writeValueAsString(fallbackDefinition);
        } catch (Exception e) {
            log.error("Failed to create fallback route definition: {}", e.getMessage());
            // Ultimate fallback
            return String.format("{\"routeId\":\"%s\",\"endpointName\":\"%s\",\"uri\":\"%s\",\"httpMethod\":\"%s\",\"type\":\"emergency-fallback\"}",
                    endpoint.getId(), endpoint.getEndpointName(), endpoint.getUri(), endpoint.getHttpMethod().name());
        }
    }

    @Transactional
    public void repairNullRouteDefinitions() {
        log.info("Starting repair of routes with null route definitions...");

        List<DynamicEndpoint> endpointsWithNullRoutes = repository.findByRouteDefinitionIsNull();

        if (endpointsWithNullRoutes.isEmpty()) {
            log.info("No routes with null route definitions found");
            return;
        }

        log.info("Found {} endpoints with null route definitions", endpointsWithNullRoutes.size());

        int repairedCount = 0;
        int failedCount = 0;

        for (DynamicEndpoint endpoint : endpointsWithNullRoutes) {
            try {
                log.info("Repairing route definition for endpoint: {} ({})",
                        endpoint.getEndpointName(), endpoint.getId());

                // Tạo route definition từ endpoint configuration
                String routeDefinitionJson = createRouteDefinitionFromEndpoint(endpoint);

                // Update entity
                endpoint.setRouteDefinition(routeDefinitionJson);
                endpoint.setUpdatedAt(LocalDateTime.now());
                repository.save(endpoint);

                // Update Redis cache nếu route đang active
                if (endpoint.getStatus() == DynamicEndpoint.EndpointStatus.ACTIVE) {
                    updateRedisRouteDefinition(endpoint.getId(), routeDefinitionJson);
                }

                repairedCount++;
                log.info("Successfully repaired route definition for endpoint {}", endpoint.getId());

            } catch (Exception e) {
                failedCount++;
                log.error("Failed to repair route definition for endpoint {}: {}",
                        endpoint.getId(), e.getMessage());
            }
        }

        log.info("Route definition repair completed: {} repaired, {} failed", repairedCount, failedCount);
    }

    private String createRouteDefinitionFromEndpoint(DynamicEndpoint endpoint) throws Exception {
        Map<String, Object> routeDefinition = new HashMap<>();

        // Basic route info
        routeDefinition.put("routeId", endpoint.getId().toString());
        routeDefinition.put("endpointName", endpoint.getEndpointName());
        routeDefinition.put("uri", endpoint.getUri());
        routeDefinition.put("httpMethod", endpoint.getHttpMethod().name());

        // Route configuration
        Map<String, Object> configuration = new HashMap<>();
        configuration.put("sqlQuery", endpoint.getSqlQuery());
        configuration.put("databaseConnectionId", endpoint.getDatabaseConnectionId());
        configuration.put("cacheEnabled", endpoint.getCacheEnabled());
        configuration.put("cacheDurationSeconds", endpoint.getCacheDurationSeconds());
        configuration.put("rateLimitEnabled", endpoint.getRateLimitEnabled());
        configuration.put("rateLimitRequestsPerMinute", endpoint.getRateLimitRequestsPerMinute());

        // Additional metadata
        configuration.put("status", endpoint.getStatus().name());
        configuration.put("version", endpoint.getVersion());
        configuration.put("createdAt", endpoint.getCreatedAt().toString());

        routeDefinition.put("configuration", configuration);
        routeDefinition.put("fromEndpoint", "servlet:" + endpoint.getUri() + "?httpMethodRestrict=" + endpoint.getHttpMethod().name());
        routeDefinition.put("repairedAt", Instant.now().toString());
        routeDefinition.put("type", "repaired");

        return objectMapper.writeValueAsString(routeDefinition);
    }

    private void updateRedisRouteDefinition(UUID endpointId, String routeDefinitionJson) {
        try {
            // Get existing message from Redis
            Object existingValue = redisTemplate.opsForHash().get("active-routes", endpointId.toString());

            if (existingValue != null) {
                RouteDefinitionMessage existingMessage;

                if (existingValue instanceof RouteDefinitionMessage) {
                    existingMessage = (RouteDefinitionMessage) existingValue;
                } else {
                    existingMessage = objectMapper.convertValue(existingValue, RouteDefinitionMessage.class);
                }

                // Create updated message with new route definition
                RouteDefinitionMessage updatedMessage = RouteDefinitionMessage.builder()
                        .routeId(existingMessage.getRouteId())
                        .routeDefinition(routeDefinitionJson) // ✅ Updated route definition
                        .action(existingMessage.getAction())
                        .nodeId(existingMessage.getNodeId())
                        .timestamp(Instant.now()) // ✅ Updated timestamp
                        .endpointName(existingMessage.getEndpointName())
                        .uri(existingMessage.getUri())
                        .httpMethod(existingMessage.getHttpMethod())
                        .build();

                // Update Redis
                redisTemplate.opsForHash().put("active-routes", endpointId.toString(), updatedMessage);

                log.info("Updated Redis route definition for endpoint {}", endpointId);
            }
        } catch (Exception e) {
            log.warn("Failed to update Redis route definition for endpoint {}: {}", endpointId, e.getMessage());
        }
    }

    public Map<String, Object> validateAndRepairRedisRoutes() {
        log.info("Starting validation and repair of Redis routes...");

        Map<String, Object> result = new HashMap<>();
        int totalRoutes = 0;
        int validRoutes = 0;
        int repairedRoutes = 0;
        int corruptedRoutes = 0;
        List<String> errors = new ArrayList<>();

        try {
            Map<Object, Object> activeRoutes = redisTemplate.opsForHash().entries("active-routes");
            totalRoutes = activeRoutes.size();

            log.info("Found {} routes in Redis cache", totalRoutes);

            for (Map.Entry<Object, Object> entry : activeRoutes.entrySet()) {
                String routeKey = entry.getKey().toString();

                try {
                    if (entry.getValue() == null) {
                        log.warn("Route {} has null value, removing...", routeKey);
                        redisTemplate.opsForHash().delete("active-routes", routeKey);
                        corruptedRoutes++;
                        continue;
                    }

                    RouteDefinitionMessage message = convertToRouteDefinitionMessage(entry.getValue());

                    if (isValidRouteDefinitionMessage(message)) {
                        validRoutes++;
                    } else {
                        // Try to repair
                        if (repairRedisRoute(routeKey, message)) {
                            repairedRoutes++;
                        } else {
                            corruptedRoutes++;
                            errors.add("Failed to repair route: " + routeKey);
                        }
                    }

                } catch (Exception e) {
                    log.error("Error processing route {}: {}", routeKey, e.getMessage());
                    corruptedRoutes++;
                    errors.add("Error processing route " + routeKey + ": " + e.getMessage());
                }
            }

        } catch (Exception e) {
            log.error("Failed to validate Redis routes: {}", e.getMessage());
            errors.add("Failed to validate Redis routes: " + e.getMessage());
        }

        result.put("totalRoutes", totalRoutes);
        result.put("validRoutes", validRoutes);
        result.put("repairedRoutes", repairedRoutes);
        result.put("corruptedRoutes", corruptedRoutes);
        result.put("errors", errors);
        result.put("timestamp", Instant.now().toString());

        log.info("Redis route validation completed: {} total, {} valid, {} repaired, {} corrupted",
                totalRoutes, validRoutes, repairedRoutes, corruptedRoutes);

        return result;
    }

    private boolean repairRedisRoute(String routeKey, RouteDefinitionMessage message) {
        try {
            // Try to find endpoint in database
            UUID endpointId = UUID.fromString(routeKey);
            Optional<DynamicEndpoint> endpointOpt = repository.findById(endpointId);

            if (endpointOpt.isEmpty()) {
                log.warn("Cannot repair route {} - endpoint not found in database", routeKey);
                return false;
            }

            DynamicEndpoint endpoint = endpointOpt.get();

            // Create repaired message
            String routeDefinition = endpoint.getRouteDefinition();
            if (routeDefinition == null || routeDefinition.trim().isEmpty()) {
                routeDefinition = createRouteDefinitionFromEndpoint(endpoint);
            }

            RouteDefinitionMessage repairedMessage = RouteDefinitionMessage.builder()
                    .routeId(endpoint.getId())
                    .routeDefinition(routeDefinition)
                    .action(message.getAction() != null ? message.getAction() : RouteDeployedEvent.RouteAction.DEPLOY)
                    .nodeId(message.getNodeId() != null ? message.getNodeId() : nodeService.getNodeId())
                    .timestamp(Instant.now())
                    .endpointName(endpoint.getEndpointName())
                    .uri(endpoint.getUri())
                    .httpMethod(endpoint.getHttpMethod().name())
                    .build();

            // Update Redis
            redisTemplate.opsForHash().put("active-routes", routeKey, repairedMessage);

            log.info("Successfully repaired Redis route {}", routeKey);
            return true;

        } catch (Exception e) {
            log.error("Failed to repair Redis route {}: {}", routeKey, e.getMessage());
            return false;
        }
    }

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

    private boolean isValidRouteDefinitionMessage(RouteDefinitionMessage message) {
        if (message == null) return false;
        if (message.getRouteId() == null) return false;
        if (message.getRouteDefinition() == null || message.getRouteDefinition().trim().isEmpty()) return false;
        if (message.getEndpointName() == null || message.getEndpointName().trim().isEmpty()) return false;
        if (message.getAction() == null) return false;

        try {
            String routeDefinition = message.getRouteDefinition().trim();
            if (!routeDefinition.startsWith("{") && !routeDefinition.startsWith("[")) return false;
            objectMapper.readTree(routeDefinition);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}