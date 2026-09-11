package com.th.dynamic.dto;

import com.th.dynamic.entity.DynamicEndpoint;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DynamicEndpointDto {
    private UUID id;
    private String endpointName;
    private String uri;
    private DynamicEndpoint.HttpMethod httpMethod;
    private String description;
    private String sqlQuery;
    private UUID databaseConnectionId;
    private String databaseConnectionName;
    private DynamicEndpoint.EndpointStatus status;
    private List<ParameterDefinition> queryParameters;
    private List<ParameterDefinition> pathParameters;
    private Map<String, String> requestHeaders;
    private String requestSchema;
    private String responseSchema;
    private String preProcessor;
    private String postProcessor;
    private String errorHandler;
    private Boolean cacheEnabled;
    private Integer cacheDurationSeconds;
    private Boolean rateLimitEnabled;
    private Integer rateLimitRequestsPerMinute;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private Integer version;
    private Boolean isLatest;
}