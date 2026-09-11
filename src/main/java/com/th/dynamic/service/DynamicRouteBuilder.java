package com.th.dynamic.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.dto.TestEndpointRequest;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.processor.JsonResponseProcessor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.CamelContext;
import org.apache.camel.Exchange;
import org.apache.camel.ProducerTemplate;
import org.apache.camel.builder.RouteBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * Dynamic Route Builder for creating Camel routes from endpoint configurations
 */
@Component
@Slf4j
public class DynamicRouteBuilder {

    private final CamelContext camelContext;
    private final DynamicProcessor dynamicProcessor;
    private final ProducerTemplate producerTemplate;
    private final CacheService cacheService;
    private final ObjectMapper objectMapper;
    private final JsonResponseProcessor jsonResponseProcessor;

    @Autowired
    public DynamicRouteBuilder(CamelContext camelContext,
                               DynamicProcessor dynamicProcessor,
                               ProducerTemplate producerTemplate,
                               CacheService cacheService,
                               ObjectMapper objectMapper, JsonResponseProcessor jsonResponseProcessor) {
        this.camelContext = camelContext;
        this.dynamicProcessor = dynamicProcessor;
        this.producerTemplate = producerTemplate;
        this.cacheService = cacheService;
        this.objectMapper = objectMapper;
        this.jsonResponseProcessor = jsonResponseProcessor;
    }

    /**
     * Build and deploy a dynamic route for the given endpoint
     */
    public RouteDefinitionInfo buildAndDeployRoute(DynamicEndpoint endpoint) throws Exception {
        String routeId = endpoint.getId().toString();

        log.info("Building dynamic route for endpoint: {} ({})", endpoint.getEndpointName(), routeId);

        RouteBuilder routeBuilder = new RouteBuilder() {
            @Override
            public void configure() throws Exception {
                // Configure error handling first
                onException(Exception.class)
                        .log("Error in endpoint ${exchangeProperty.endpoint}: ${exception.message}")
                        .setHeader(Exchange.HTTP_RESPONSE_CODE, simple("500"))
                        .setHeader("Content-Type", simple("application/json; charset=UTF-8"))
                        .transform(simple("{"
                                + "\"success\": false,"
                                + "\"error\": \"${exception.message}\","
                                + "\"endpoint\": \"" + endpoint.getEndpointName() + "\","
                                + "\"timestamp\": \"" + java.time.Instant.now().toString() + "\""
                                + "}"));

                //  FIX: Build complete main route với tất cả processors cần thiết
                String fromEndpoint = buildFromEndpoint(endpoint);

                from(fromEndpoint)
                        .routeId(routeId)
                        .log("Processing request for dynamic endpoint: " + endpoint.getEndpointName())
                        .setProperty("endpoint", constant(endpoint))
                        .setProperty("endpointId", constant(routeId))
                        .setHeader("Content-Type", constant("application/json; charset=UTF-8"))

                        // Check cache if enabled
                        .choice()
                        .when(simple("${exchangeProperty.endpoint.cacheEnabled} == true"))
                        .to("direct:cache-check-" + routeId)
                        .otherwise()
                        .to("direct:execute-" + routeId)
                        .end();

                //  FIX: Cache check route
                from("direct:cache-check-" + routeId)
                        .routeId("cache-check-" + routeId)
                        .log("Checking cache for endpoint: " + endpoint.getEndpointName())
                        .process(exchange -> {
                            try {
                                String cacheKey = buildCacheKey(endpoint, exchange);
                                if (cacheService.isCached(cacheKey)) {
                                    Object cachedResult = cacheService.getFromCache(cacheKey);
                                    exchange.getIn().setBody(cachedResult);
                                    exchange.getIn().setHeader("X-Cache-Hit", true);
                                    log.debug("Cache hit for endpoint: {}", endpoint.getEndpointName());
                                } else {
                                    exchange.getIn().setHeader("X-Cache-Hit", false);
                                    exchange.setProperty("cacheKey", cacheKey);
                                }
                            } catch (Exception e) {
                                log.warn("Cache check failed for endpoint {}: {}",
                                        endpoint.getEndpointName(), e.getMessage());
                                exchange.getIn().setHeader("X-Cache-Hit", false);
                            }
                        })
                        .choice()
                        .when(header("X-Cache-Hit").isEqualTo(true))
                        .log("Returning cached result for: " + endpoint.getEndpointName())
                        .process(jsonResponseProcessor)
                        .otherwise()
                        .to("direct:execute-" + routeId)
                        .end();

                //  FIX: Main execution route
                from("direct:execute-" + routeId)
                        .routeId("execute-" + routeId)
                        .log("Executing endpoint: " + endpoint.getEndpointName())
                        .choice()
                        .when(simple("${exchangeProperty.endpoint.httpMethod} == 'GET'"))
                        .to("direct:process-get-" + routeId)
                        .when(simple("${exchangeProperty.endpoint.httpMethod} == 'POST'"))
                        .to("direct:process-post-" + routeId)
                        .when(simple("${exchangeProperty.endpoint.httpMethod} == 'PUT'"))
                        .to("direct:process-put-" + routeId)
                        .when(simple("${exchangeProperty.endpoint.httpMethod} == 'DELETE'"))
                        .to("direct:process-delete-" + routeId)
                        .otherwise()
                        .log("Unsupported HTTP method: ${exchangeProperty.endpoint.httpMethod}")
                        .setHeader(Exchange.HTTP_RESPONSE_CODE, constant(405))
                        .transform().constant("{"
                                + "\"success\": false,"
                                + "\"error\": \"Method not allowed\""
                                + "}")
                        .end()
                        .process(jsonResponseProcessor)

                        // Cache result if enabled and no cache hit
                        .choice()
                        .when(simple("${exchangeProperty.endpoint.cacheEnabled} == true && ${header.X-Cache-Hit} != true"))
                        .process(exchange -> {
                            try {
                                String cacheKey = (String) exchange.getProperty("cacheKey");
                                if (cacheKey != null && exchange.getIn().getBody() != null) {
                                    int cacheDuration = endpoint.getCacheDurationSeconds() != null ?
                                            endpoint.getCacheDurationSeconds() : 3600;
                                    cacheService.setToCache(cacheKey, exchange.getIn().getBody(), cacheDuration);
                                    log.debug("Cached result for endpoint: {}", endpoint.getEndpointName());
                                }
                            } catch (Exception e) {
                                log.warn("Failed to cache result for endpoint {}: {}",
                                        endpoint.getEndpointName(), e.getMessage());
                            }
                        })
                        .end();

                //  FIX: HTTP method specific processing routes
                from("direct:process-get-" + routeId)
                        .routeId("process-get-" + routeId)
                        .log("Processing GET request for: " + endpoint.getEndpointName())
                        .process(dynamicProcessor);

                from("direct:process-post-" + routeId)
                        .routeId("process-post-" + routeId)
                        .log("Processing POST request for: " + endpoint.getEndpointName())
                        .process(dynamicProcessor);

                from("direct:process-put-" + routeId)
                        .routeId("process-put-" + routeId)
                        .log("Processing PUT request for: " + endpoint.getEndpointName())
                        .process(dynamicProcessor);

                from("direct:process-delete-" + routeId)
                        .routeId("process-delete-" + routeId)
                        .log("Processing DELETE request for: " + endpoint.getEndpointName())
                        .process(dynamicProcessor);
            }
        };

        // Deploy the route
        camelContext.addRoutes(routeBuilder);

        //  FIX: Create complete route definition JSON
        String routeDefinitionJson = createCompleteRouteDefinitionJson(endpoint, routeId);

        //  FIX: Return complete route info
        RouteDefinitionInfo routeInfo = new RouteDefinitionInfo(routeId, routeDefinitionJson);

        log.info("Successfully built and deployed route: {} for endpoint: {}", routeId, endpoint.getEndpointName());

        return routeInfo;
    }

    private String createCompleteRouteDefinitionJson(DynamicEndpoint endpoint, String routeId) {
        try {
            Map<String, Object> routeDefinition = new HashMap<>();
            routeDefinition.put("routeId", routeId);
            routeDefinition.put("endpointName", endpoint.getEndpointName());
            routeDefinition.put("uri", endpoint.getUri());
            routeDefinition.put("httpMethod", endpoint.getHttpMethod().name());
            routeDefinition.put("fromEndpoint", buildFromEndpoint(endpoint));

            //  THÊM: Processor definitions
            Map<String, Object> processors = new HashMap<>();
            processors.put("hasMainRoute", true);
            processors.put("hasCacheCheck", endpoint.getCacheEnabled());
            processors.put("hasExecutionRoute", true);
            processors.put("hasMethodProcessing", true);
            processors.put("hasErrorHandling", true);

            routeDefinition.put("processors", processors);

            // Configuration
            Map<String, Object> configuration = new HashMap<>();
            configuration.put("sqlQuery", endpoint.getSqlQuery());
            configuration.put("databaseConnectionId", endpoint.getDatabaseConnectionId());
            configuration.put("cacheEnabled", endpoint.getCacheEnabled());
            configuration.put("cacheDurationSeconds", endpoint.getCacheDurationSeconds());
            configuration.put("rateLimitEnabled", endpoint.getRateLimitEnabled());
            configuration.put("rateLimitRequestsPerMinute", endpoint.getRateLimitRequestsPerMinute());

            routeDefinition.put("configuration", configuration);
            routeDefinition.put("timestamp", java.time.Instant.now().toString());

            return objectMapper.writeValueAsString(routeDefinition);

        } catch (Exception e) {
            log.error("Failed to create complete route definition JSON for endpoint {}: {}",
                    endpoint.getId(), e.getMessage());
            // Fallback to simple JSON
            return String.format("{\"routeId\":\"%s\",\"endpointName\":\"%s\",\"uri\":\"%s\",\"httpMethod\":\"%s\",\"hasProcessors\":true}",
                    routeId, endpoint.getEndpointName(), endpoint.getUri(), endpoint.getHttpMethod().name());
        }
    }

    private String buildCacheKey(DynamicEndpoint endpoint, Exchange exchange) {
        StringBuilder keyBuilder = new StringBuilder();
        keyBuilder.append("endpoint:").append(endpoint.getId());
        keyBuilder.append(":").append(endpoint.getHttpMethod().name());

        // Add query parameters to cache key
        String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
        if (queryString != null && !queryString.isEmpty()) {
            keyBuilder.append(":").append(queryString.hashCode());
        }

        // Add request body hash for POST/PUT
        if (exchange.getIn().getBody() != null) {
            keyBuilder.append(":").append(exchange.getIn().getBody().toString().hashCode());
        }

        return keyBuilder.toString();
    }

    /**
     * Generate cache key for the request
     */
    private String generateCacheKey(DynamicEndpoint endpoint, Exchange exchange) {
        StringBuilder keyBuilder = new StringBuilder();
        keyBuilder.append("endpoint:").append(endpoint.getId()).append(":");

        // Add query parameters to cache key
        Object queryParams = exchange.getIn().getHeader("CamelHttpQuery");
        if (queryParams != null) {
            keyBuilder.append("query:").append(queryParams.toString().hashCode()).append(":");
        }

        // Add path parameters to cache key
        Object pathParams = exchange.getIn().getHeader("CamelHttpPath");
        if (pathParams != null) {
            keyBuilder.append("path:").append(pathParams.toString().hashCode()).append(":");
        }

        // Add request body hash if present (for POST/PUT)
        Object body = exchange.getIn().getBody();
        if (body != null) {
            keyBuilder.append("body:").append(body.toString().hashCode());
        }

        return keyBuilder.toString();
    }

    /**
     * Tạo route definition JSON từ endpoint configuration
     */
    private String createRouteDefinitionJson(DynamicEndpoint endpoint, String routeId) {
        try {
            Map<String, Object> routeDefinition = new HashMap<>();

            // Basic route info
            routeDefinition.put("routeId", routeId);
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

            // Route definition structure
            routeDefinition.put("configuration", configuration);
            routeDefinition.put("fromEndpoint", buildFromEndpoint(endpoint));
            routeDefinition.put("timestamp", java.time.Instant.now().toString());

            return objectMapper.writeValueAsString(routeDefinition);

        } catch (Exception e) {
            log.error("Failed to create route definition JSON for endpoint {}: {}",
                    endpoint.getId(), e.getMessage());
            // Fallback to simple JSON
            return String.format("{\"routeId\":\"%s\",\"endpointName\":\"%s\",\"uri\":\"%s\",\"httpMethod\":\"%s\"}",
                    routeId, endpoint.getEndpointName(), endpoint.getUri(), endpoint.getHttpMethod().name());
        }
    }

    /**
     * Build servlet endpoint URI for the route
     */
    private String buildFromEndpoint(DynamicEndpoint endpoint) {
        StringBuilder sb = new StringBuilder("servlet:");
        sb.append(endpoint.getUri());
        sb.append("?httpMethodRestrict=").append(endpoint.getHttpMethod().name());
        return sb.toString();
    }

    /**
     * Test endpoint with provided request
     */
    public Map<String, Object> testEndpoint(DynamicEndpoint endpoint, TestEndpointRequest request) {
        try {
            Map<String, Object> headers = new HashMap<>();
            headers.put("CamelHttpMethod", endpoint.getHttpMethod().name());
            headers.put("CamelHttpUri", endpoint.getUri());

            if (request.getHeaders() != null) {
                headers.putAll(request.getHeaders());
            }

            if (request.getQueryParameters() != null) {
                String queryString = buildQueryString(request.getQueryParameters());
                headers.put("CamelHttpQuery", queryString);
            }

            // Send to processing route directly
            Object result = producerTemplate.requestBodyAndHeaders(
                    "direct:process-" + endpoint.getId(),
                    request.getRequestBody() != null ? request.getRequestBody().toString() : null,
                    headers
            );

            return Map.of(
                    "success", true,
                    "result", result,
                    "endpoint", endpoint.getEndpointName(),
                    "testType", "direct"
            );

        } catch (Exception e) {
            log.error("Test failed for endpoint {}: {}", endpoint.getId(), e.getMessage());
            return Map.of(
                    "success", false,
                    "error", e.getMessage(),
                    "endpoint", endpoint.getEndpointName(),
                    "body", request.getRequestBody() != null ? request.getRequestBody().toString() : null
            );
        }
    }

    /**
     * Build query string from parameters map
     */
    private String buildQueryString(Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        boolean first = true;

        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!first) {
                sb.append("&");
            }
            sb.append(entry.getKey()).append("=").append(entry.getValue());
            first = false;
        }

        return sb.toString();
    }

    /**
     * Remove deployed route
     */
    public void removeRoute(String routeId) throws Exception {
        // Remove all related routes
        String[] routeIds = {
                routeId,
                "process-" + routeId,
                "cache-check-" + routeId,
                "execute-" + routeId
        };

        for (String id : routeIds) {
            if (camelContext.getRoute(id) != null) {
                camelContext.getRouteController().stopRoute(id);
                camelContext.removeRoute(id);
                log.info("Removed route: {}", id);
            }
        }
    }

    /**
     * Check if route is deployed and running
     */
    public boolean isRouteRunning(String routeId) {
        try {
            return camelContext.getRouteController().getRouteStatus(routeId).isStarted();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Get route statistics
     */
    public Map<String, Object> getRouteStatistics(String routeId) {
        Map<String, Object> stats = new HashMap<>();

        try {
            var route = camelContext.getRoute(routeId);
            if (route != null) {
                stats.put("routeId", routeId);
                stats.put("status", camelContext.getRouteController().getRouteStatus(routeId).name());
                stats.put("description", route.getDescription());
                stats.put("uptime", route.getUptime());
            }
        } catch (Exception e) {
            log.warn("Failed to get route statistics for {}: {}", routeId, e.getMessage());
        }

        return stats;
    }

    /**
     *  THÊM: Inner class để trả về thông tin route
     */
    public static class RouteDefinitionInfo {
        private final String routeId;
        private final String routeDefinitionJson;

        public RouteDefinitionInfo(String routeId, String routeDefinitionJson) {
            this.routeId = routeId;
            this.routeDefinitionJson = routeDefinitionJson;
        }

        public String getRouteId() {
            return routeId;
        }

        public String getRouteDefinitionJson() {
            return routeDefinitionJson;
        }
    }

    public void buildTestRoute(DynamicEndpoint endpoint, String testRouteId) throws Exception {
        RouteBuilder testRouteBuilder = new RouteBuilder() {
            @Override
            public void configure() throws Exception {
                from("direct:" + testRouteId)
                        .routeId(testRouteId)
                        .log("Testing endpoint: ${exchangeProperty.endpointName}")
                        .process(dynamicProcessor)
                        .log("Test completed for endpoint: ${exchangeProperty.endpointName}");
            }
        };

        camelContext.addRoutes(testRouteBuilder);
        log.info("Test route created: {}", testRouteId);
    }

    /**
     * Execute test request for endpoint
     */
    public Object executeTestRequest(DynamicEndpoint endpoint, TestEndpointRequest request) throws Exception {
        String testRouteId = "test-" + endpoint.getId();

        // Prepare headers
        Map<String, Object> headers = new HashMap<>();
        headers.put("CamelHttpMethod", endpoint.getHttpMethod().name());
        headers.put("endpoint", endpoint);
        headers.put("endpointName", endpoint.getEndpointName());

        if (request.getHeaders() != null) {
            headers.putAll(request.getHeaders());
        }

        if (request.getQueryParameters() != null) {
            String queryString = buildQueryString(request.getQueryParameters());
            headers.put("CamelHttpQuery", queryString);
        }

        // Execute via producer template
        Object result = producerTemplate.requestBodyAndHeaders(
                "direct:" + testRouteId,
                request.getRequestBody(),
                headers
        );

        return result;
    }
}