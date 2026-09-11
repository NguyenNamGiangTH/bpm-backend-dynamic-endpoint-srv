package com.th.dynamic.dto;

import com.th.dynamic.entity.DynamicEndpoint;
import jakarta.validation.constraints.*;
import lombok.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateDynamicEndpointRequest {

    @NotBlank(message = "Endpoint name is required")
    @Size(max = 100, message = "Endpoint name must not exceed 100 characters")
    private String endpointName;

    @NotBlank(message = "URI is required")
    @Pattern(regexp = "^/[a-zA-Z0-9/_-]*$", message = "Invalid URI format")
    @Size(max = 255, message = "URI must not exceed 255 characters")
    private String uri;

    @NotNull(message = "HTTP method is required")
    private DynamicEndpoint.HttpMethod httpMethod;

    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    private String description;

    private String sqlQuery;
    private UUID databaseConnectionId;
    private DynamicEndpoint.DatabaseSelectionStrategy databaseSelectionStrategy = DynamicEndpoint.DatabaseSelectionStrategy.STATIC;
    private DatabaseSelectionRule databaseSelectionRule;
    private String routeDefinition;
    private String requestSchema;
    private String responseSchema;
    private List<ParameterDefinition> queryParameters;
    private List<ParameterDefinition> pathParameters;
    private Map<String, String> requestHeaders;
    private String preProcessor;
    private String postProcessor;
    private String errorHandler;

    private Boolean cacheEnabled = false;

    @Min(value = 1, message = "Cache duration must be at least 1 second")
    @Max(value = 86400, message = "Cache duration must not exceed 24 hours")
    private Integer cacheDurationSeconds = 300;

    private Boolean rateLimitEnabled = false;

    @Min(value = 1, message = "Rate limit must be at least 1 request per minute")
    @Max(value = 10000, message = "Rate limit must not exceed 10000 requests per minute")
    private Integer rateLimitRequestsPerMinute = 60;

    @Data
    @Builder
    public static class DatabaseSelectionRule {
        private String type;
        private String parameter;
        private String headerName;
        private Map<String, String> mappings;
        private List<String> connections;
        private List<ConditionalRule> rules;
        private String defaultConnection;
        private Boolean healthCheck;

        @Data
        @Builder
        public static class ConditionalRule {
            private String condition; // SpEL expression
            private String database;
            private Integer priority;
        }
    }
}