package com.th.dynamic.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.dto.CreateDynamicEndpointRequest;
import com.th.dynamic.dto.DatabaseConnectionDto;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.exception.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class DynamicDatabaseSelector {

    private final DatabaseConnectionService connectionService;
    private final RedisTemplate<String, Object> redisTemplate;

    public UUID selectDatabase(DynamicEndpoint endpoint, Exchange exchange) {
        switch (endpoint.getDatabaseSelectionStrategy()) {
            case STATIC:
                return selectStaticDatabase(endpoint);
            case RUNTIME:
                return selectRuntimeDatabase(endpoint, exchange);
            case HEADER_BASED:
                return selectHeaderBasedDatabase(endpoint, exchange);
            case LOAD_BALANCE:
                return selectLoadBalancedDatabase(endpoint);
            case CONDITIONAL:
                return selectConditionalDatabase(endpoint, exchange);
            case TENANT_BASED:
                return selectTenantBasedDatabase(endpoint, exchange);
            default:
                throw new IllegalArgumentException("Unsupported database selection strategy");
        }
    }

    private UUID selectStaticDatabase(DynamicEndpoint endpoint) {
        if (endpoint.getDatabaseConnectionId() == null) {
            throw new IllegalStateException("Static database connection ID is required");
        }
        return endpoint.getDatabaseConnectionId();
    }

    private UUID selectRuntimeDatabase(DynamicEndpoint endpoint, Exchange exchange) {
        try {
            CreateDynamicEndpointRequest.DatabaseSelectionRule rule = parseSelectionRule(endpoint.getDatabaseSelectionRule());
            String parameterValue = extractParameterValue(exchange, rule.getParameter());
            String connectionName = rule.getMappings().getOrDefault(
                    parameterValue,
                    rule.getDefaultConnection()
            );
            return getConnectionIdByName(connectionName);
        } catch (Exception e) {
            log.error("Failed to select runtime database: {}", e.getMessage(), e);
            return selectDefaultConnection(endpoint);
        }
    }

    private UUID selectHeaderBasedDatabase(DynamicEndpoint endpoint, Exchange exchange) {
        try {
            CreateDynamicEndpointRequest.DatabaseSelectionRule rule = parseSelectionRule(endpoint.getDatabaseSelectionRule());
            String headerValue = exchange.getIn().getHeader(rule.getHeaderName(), String.class);

            if (headerValue == null) {
                log.warn("Header {} not found, using default connection", rule.getHeaderName());
                return getConnectionIdByName(rule.getDefaultConnection());
            }

            String connectionName = rule.getMappings().getOrDefault(
                    headerValue,
                    rule.getDefaultConnection()
            );

            return getConnectionIdByName(connectionName);
        } catch (Exception e) {
            log.error("Failed to select header-based database: {}", e.getMessage(), e);
            return selectDefaultConnection(endpoint);
        }
    }

    private UUID selectLoadBalancedDatabase(DynamicEndpoint endpoint) {
        try {
            CreateDynamicEndpointRequest.DatabaseSelectionRule rule = parseSelectionRule(endpoint.getDatabaseSelectionRule());
            List<String> connections = rule.getConnections();

            if (connections == null || connections.isEmpty()) {
                return selectDefaultConnection(endpoint);
            }

            // Filter healthy connections
            List<String> healthyConnections = filterHealthyConnections(connections);

            if (healthyConnections.isEmpty()) {
                log.warn("No healthy connections available, using default");
                return selectDefaultConnection(endpoint);
            }

            // Simple round-robin load balancing
            String cacheKey = "lb-counter:" + endpoint.getId();
            Long counter = redisTemplate.opsForValue().increment(cacheKey);
            if (counter == null) counter = 1L;

            int index = (int) (counter % healthyConnections.size());
            String selectedConnection = healthyConnections.get(index);

            return getConnectionIdByName(selectedConnection);

        } catch (Exception e) {
            log.error("Failed to select load-balanced database: {}", e.getMessage(), e);
            return selectDefaultConnection(endpoint);
        }
    }

    private UUID selectConditionalDatabase(DynamicEndpoint endpoint, Exchange exchange) {
        try {
            CreateDynamicEndpointRequest.DatabaseSelectionRule rule = parseSelectionRule(endpoint.getDatabaseSelectionRule());

            // FIXED: Use getRules() instead of getConditionalRules()
            List<CreateDynamicEndpointRequest.DatabaseSelectionRule.ConditionalRule> rules = rule.getRules();
            if (rules == null || rules.isEmpty()) {
                log.warn("No conditional rules found, using default connection");
                return getConnectionIdByName(rule.getDefaultConnection());
            }

            // FIXED: Use explicit type for lambda parameter to resolve getPriority()
            List<CreateDynamicEndpointRequest.DatabaseSelectionRule.ConditionalRule> sortedRules =
                    rules.stream()
                            .sorted(Comparator.comparing((CreateDynamicEndpointRequest.DatabaseSelectionRule.ConditionalRule r) ->
                                    r.getPriority() != null ? r.getPriority() : Integer.MAX_VALUE))
                            .collect(Collectors.toList());

            // Evaluate conditions using SpEL
            SpelExpressionParser parser = new SpelExpressionParser();
            EvaluationContext context = createEvaluationContext(exchange);

            for (CreateDynamicEndpointRequest.DatabaseSelectionRule.ConditionalRule conditionalRule : sortedRules) {
                try {
                    Expression expression = parser.parseExpression(conditionalRule.getCondition());
                    Boolean result = expression.getValue(context, Boolean.class);

                    if (Boolean.TRUE.equals(result)) {
                        return getConnectionIdByName(conditionalRule.getDatabase());
                    }
                } catch (Exception e) {
                    log.warn("Failed to evaluate condition '{}': {}",
                            conditionalRule.getCondition(), e.getMessage());
                }
            }

            return getConnectionIdByName(rule.getDefaultConnection());

        } catch (Exception e) {
            log.error("Failed to select conditional database: {}", e.getMessage(), e);
            return selectDefaultConnection(endpoint);
        }
    }

    private UUID selectTenantBasedDatabase(DynamicEndpoint endpoint, Exchange exchange) {
        try {
            String tenantId = extractTenantId(exchange);  // FIXED: Implemented below

            if (tenantId == null) {
                throw new IllegalStateException("Tenant ID not found in request");
            }

            String cacheKey = "tenant-database:" + tenantId;
            String connectionName = (String) redisTemplate.opsForValue().get(cacheKey);

            if (connectionName == null) {
                connectionName = loadTenantDatabaseMapping(tenantId);  // FIXED: Implemented below
                redisTemplate.opsForValue().set(cacheKey, connectionName, Duration.ofMinutes(30));
            }

            return getConnectionIdByName(connectionName);

        } catch (Exception e) {
            log.error("Failed to select tenant-based database: {}", e.getMessage(), e);
            return selectDefaultConnection(endpoint);
        }
    }

    // FIXED: Implemented missing helper methods

    /**
     * FIXED: Create evaluation context for SpEL expressions
     */
    private EvaluationContext createEvaluationContext(Exchange exchange) {
        StandardEvaluationContext context = new StandardEvaluationContext();

        // Add exchange properties
        context.setVariable("exchange", exchange);

        // Add headers
        Map<String, Object> headers = exchange.getIn().getHeaders();
        for (Map.Entry<String, Object> entry : headers.entrySet()) {
            context.setVariable("header_" + entry.getKey().replace("-", "_"), entry.getValue());
        }

        // Add query parameters
        String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
        if (queryString != null) {
            Map<String, String> queryParams = parseQueryString(queryString);
            for (Map.Entry<String, String> entry : queryParams.entrySet()) {
                context.setVariable("param_" + entry.getKey(), entry.getValue());
            }
        }

        // Add body if it's a Map
        Object body = exchange.getIn().getBody();
        if (body instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> bodyMap = (Map<String, Object>) body;
            for (Map.Entry<String, Object> entry : bodyMap.entrySet()) {
                context.setVariable("body_" + entry.getKey(), entry.getValue());
            }
        }

        return context;
    }

    /**
     * FIXED: Extract tenant ID from request
     */
    private String extractTenantId(Exchange exchange) {
        // Try to extract from JWT token (if present)
        String authHeader = exchange.getIn().getHeader("Authorization", String.class);
        if (authHeader != null && authHeader.startsWith("Bearer ")) {
            // In a real implementation, you would decode the JWT token here
            // For now, we'll look for tenant info in other places
        }

        // Try to extract from custom header
        String tenantHeader = exchange.getIn().getHeader("X-Tenant-ID", String.class);
        if (tenantHeader != null) {
            return tenantHeader;
        }

        // Try to extract from query parameter
        String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
        if (queryString != null) {
            Map<String, String> params = parseQueryString(queryString);
            String tenantParam = params.get("tenant_id");
            if (tenantParam != null) {
                return tenantParam;
            }
        }

        // Try to extract from request body
        Object body = exchange.getIn().getBody();
        if (body instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> bodyMap = (Map<String, Object>) body;
            Object tenantId = bodyMap.get("tenantId");
            if (tenantId != null) {
                return tenantId.toString();
            }
        }

        return null;
    }

    /**
     * FIXED: Load tenant database mapping
     */
    private String loadTenantDatabaseMapping(String tenantId) {
        // In a real implementation, this would load from a database or configuration service
        // For now, we'll use a simple mapping strategy

        String cacheKey = "tenant-mapping:" + tenantId;
        String connectionName = (String) redisTemplate.opsForValue().get(cacheKey);

        if (connectionName != null) {
            return connectionName;
        }

        // Default tenant mapping logic - you can customize this
        // Example: tenant "company1" -> "company1_db", "company2" -> "company2_db"
        connectionName = tenantId + "_db";

        // Check if this connection exists
        try {
            DatabaseConnectionDto connection = connectionService.getConnectionByName(connectionName);
            if (connection != null) {
                // Cache the mapping
                redisTemplate.opsForValue().set(cacheKey, connectionName, Duration.ofHours(1));
                return connectionName;
            }
        } catch (Exception e) {
            log.warn("Tenant-specific database {} not found for tenant {}", connectionName, tenantId);
        }

        // Fall back to default connection for tenant
        connectionName = "default_tenant_db";
        redisTemplate.opsForValue().set(cacheKey, connectionName, Duration.ofMinutes(10));

        return connectionName;
    }

    /**
     * FIXED: Parse query string into key-value pairs
     */
    private Map<String, String> parseQueryString(String queryString) {
        Map<String, String> params = new HashMap<>();

        if (queryString == null || queryString.trim().isEmpty()) {
            return params;
        }

        String[] pairs = queryString.split("&");
        for (String pair : pairs) {
            String[] keyValue = pair.split("=", 2);
            if (keyValue.length == 2) {
                try {
                    String key = java.net.URLDecoder.decode(keyValue[0], "UTF-8");
                    String value = java.net.URLDecoder.decode(keyValue[1], "UTF-8");
                    params.put(key, value);
                } catch (Exception e) {
                    log.warn("Failed to decode query parameter: {}", pair);
                }
            } else if (keyValue.length == 1) {
                params.put(keyValue[0], "");
            }
        }

        return params;
    }

    // Other existing helper methods...

    private String extractParameterValue(Exchange exchange, String parameterName) {
        String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
        if (queryString != null) {
            Map<String, String> params = parseQueryString(queryString);
            if (params.containsKey(parameterName)) {
                return params.get(parameterName);
            }
        }

        Object body = exchange.getIn().getBody();
        if (body instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> bodyMap = (Map<String, Object>) body;
            Object value = bodyMap.get(parameterName);
            return value != null ? value.toString() : null;
        }

        return null;
    }

    private CreateDynamicEndpointRequest.DatabaseSelectionRule parseSelectionRule(String ruleJson) {
        try {
            ObjectMapper mapper = new ObjectMapper();
            return mapper.readValue(ruleJson, CreateDynamicEndpointRequest.DatabaseSelectionRule.class);
        } catch (Exception e) {
            log.error("Failed to parse database selection rule: {}", e.getMessage(), e);
            throw new IllegalArgumentException("Invalid database selection rule", e);
        }
    }

    private UUID getConnectionIdByName(String connectionName) {
        String cacheKey = "connection-name-to-id:" + connectionName;
        String cachedId = (String) redisTemplate.opsForValue().get(cacheKey);

        if (cachedId != null) {
            return UUID.fromString(cachedId);
        }

        DatabaseConnectionDto connection = connectionService.getConnectionByName(connectionName);  // FIXED: Will implement in service
        if (connection == null) {
            throw new EntityNotFoundException("Database connection not found: " + connectionName);
        }

        redisTemplate.opsForValue().set(cacheKey, connection.getId().toString(), Duration.ofMinutes(30));
        return connection.getId();
    }

    private List<String> filterHealthyConnections(List<String> connections) {
        return connections.stream()
                .filter(this::isConnectionHealthy)
                .collect(Collectors.toList());
    }

    private boolean isConnectionHealthy(String connectionName) {
        String healthKey = "connection-health:" + connectionName;
        String health = (String) redisTemplate.opsForValue().get(healthKey);
        return !"UNHEALTHY".equals(health);
    }

    private UUID selectDefaultConnection(DynamicEndpoint endpoint) {
        if (endpoint.getDatabaseConnectionId() != null) {
            return endpoint.getDatabaseConnectionId();
        }

        List<DatabaseConnectionDto> activeConnections = connectionService.getActiveConnections();
        if (activeConnections.isEmpty()) {
            throw new IllegalStateException("No active database connections available");
        }

        return activeConnections.get(0).getId();
    }
}
