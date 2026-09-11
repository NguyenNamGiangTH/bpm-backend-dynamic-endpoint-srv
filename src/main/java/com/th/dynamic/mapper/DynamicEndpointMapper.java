package com.th.dynamic.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.dto.DynamicEndpointDto;
import com.th.dynamic.dto.ParameterDefinition;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.service.DatabaseConnectionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Mapper class for converting between DynamicEndpoint entity and DTO
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DynamicEndpointMapper {

    private final ObjectMapper objectMapper;
    private final DatabaseConnectionService connectionService;

    /**
     * Convert DynamicEndpoint entity to DTO
     */
    public DynamicEndpointDto toDto(DynamicEndpoint entity) {
        if (entity == null) {
            return null;
        }

        DynamicEndpointDto.DynamicEndpointDtoBuilder builder = DynamicEndpointDto.builder()
                .id(entity.getId())
                .endpointName(entity.getEndpointName())
                .uri(entity.getUri())
                .httpMethod(entity.getHttpMethod())
                .description(entity.getDescription())
                .sqlQuery(entity.getSqlQuery())
                .databaseConnectionId(entity.getDatabaseConnectionId())
                .status(entity.getStatus())
                .requestSchema(entity.getRequestSchema())
                .responseSchema(entity.getResponseSchema())
                .preProcessor(entity.getPreProcessor())
                .postProcessor(entity.getPostProcessor())
                .errorHandler(entity.getErrorHandler())
                .cacheEnabled(entity.getCacheEnabled())
                .cacheDurationSeconds(entity.getCacheDurationSeconds())
                .rateLimitEnabled(entity.getRateLimitEnabled())
                .rateLimitRequestsPerMinute(entity.getRateLimitRequestsPerMinute())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .version(entity.getVersion())
                .isLatest(entity.getIsLatest());

        // Deserialize complex JSON fields
        try {
            if (entity.getQueryParameters() != null) {
                List<ParameterDefinition> queryParams = objectMapper.readValue(
                        entity.getQueryParameters(),
                        new TypeReference<List<ParameterDefinition>>() {}
                );
                builder.queryParameters(queryParams);
            }

            if (entity.getPathParameters() != null) {
                List<ParameterDefinition> pathParams = objectMapper.readValue(
                        entity.getPathParameters(),
                        new TypeReference<List<ParameterDefinition>>() {}
                );
                builder.pathParameters(pathParams);
            }

            if (entity.getRequestHeaders() != null) {
                Map<String, String> headers = objectMapper.readValue(
                        entity.getRequestHeaders(),
                        new TypeReference<Map<String, String>>() {}
                );
                builder.requestHeaders(headers);
            }

        } catch (JsonProcessingException e) {
            log.warn("Failed to deserialize JSON fields for endpoint {}: {}",
                    entity.getId(), e.getMessage());
        }

        // Get database connection name if available
        if (entity.getDatabaseConnectionId() != null) {
            try {
                var connection = connectionService.getConnectionById(entity.getDatabaseConnectionId());
                builder.databaseConnectionName(connection.getConnectionName());
            } catch (Exception e) {
                log.warn("Failed to get database connection name for endpoint {}: {}",
                        entity.getId(), e.getMessage());
            }
        }

        return builder.build();
    }

    /**
     * Convert DTO to DynamicEndpoint entity
     */
    public DynamicEndpoint toEntity(DynamicEndpointDto dto) {
        if (dto == null) {
            return null;
        }

        DynamicEndpoint.DynamicEndpointBuilder builder = DynamicEndpoint.builder()
                .id(dto.getId())
                .endpointName(dto.getEndpointName())
                .uri(dto.getUri())
                .httpMethod(dto.getHttpMethod())
                .description(dto.getDescription())
                .sqlQuery(dto.getSqlQuery())
                .databaseConnectionId(dto.getDatabaseConnectionId())
                .status(dto.getStatus())
                .requestSchema(dto.getRequestSchema())
                .responseSchema(dto.getResponseSchema())
                .preProcessor(dto.getPreProcessor())
                .postProcessor(dto.getPostProcessor())
                .errorHandler(dto.getErrorHandler())
                .cacheEnabled(dto.getCacheEnabled())
                .cacheDurationSeconds(dto.getCacheDurationSeconds())
                .rateLimitEnabled(dto.getRateLimitEnabled())
                .rateLimitRequestsPerMinute(dto.getRateLimitRequestsPerMinute())
                .createdAt(dto.getCreatedAt())
                .updatedAt(dto.getUpdatedAt())
                .createdBy(dto.getCreatedBy())
                .version(dto.getVersion())
                .isLatest(dto.getIsLatest());

        // Serialize complex fields to JSON
        try {
            if (dto.getQueryParameters() != null) {
                builder.queryParameters(objectMapper.writeValueAsString(dto.getQueryParameters()));
            }

            if (dto.getPathParameters() != null) {
                builder.pathParameters(objectMapper.writeValueAsString(dto.getPathParameters()));
            }

            if (dto.getRequestHeaders() != null) {
                builder.requestHeaders(objectMapper.writeValueAsString(dto.getRequestHeaders()));
            }

        } catch (JsonProcessingException e) {
            log.error("Failed to serialize JSON fields for DTO: {}", e.getMessage());
            throw new RuntimeException("Failed to serialize endpoint configuration", e);
        }

        return builder.build();
    }

    /**
     * Update existing entity with DTO data
     */
    public void updateEntityFromDto(DynamicEndpointDto dto, DynamicEndpoint entity) {
        if (dto == null || entity == null) {
            return;
        }

        if (dto.getEndpointName() != null) {
            entity.setEndpointName(dto.getEndpointName());
        }
        if (dto.getUri() != null) {
            entity.setUri(dto.getUri());
        }
        if (dto.getHttpMethod() != null) {
            entity.setHttpMethod(dto.getHttpMethod());
        }
        if (dto.getDescription() != null) {
            entity.setDescription(dto.getDescription());
        }
        if (dto.getSqlQuery() != null) {
            entity.setSqlQuery(dto.getSqlQuery());
        }
        if (dto.getDatabaseConnectionId() != null) {
            entity.setDatabaseConnectionId(dto.getDatabaseConnectionId());
        }
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        if (dto.getRequestSchema() != null) {
            entity.setRequestSchema(dto.getRequestSchema());
        }
        if (dto.getResponseSchema() != null) {
            entity.setResponseSchema(dto.getResponseSchema());
        }
        if (dto.getPreProcessor() != null) {
            entity.setPreProcessor(dto.getPreProcessor());
        }
        if (dto.getPostProcessor() != null) {
            entity.setPostProcessor(dto.getPostProcessor());
        }
        if (dto.getErrorHandler() != null) {
            entity.setErrorHandler(dto.getErrorHandler());
        }
        if (dto.getCacheEnabled() != null) {
            entity.setCacheEnabled(dto.getCacheEnabled());
        }
        if (dto.getCacheDurationSeconds() != null) {
            entity.setCacheDurationSeconds(dto.getCacheDurationSeconds());
        }
        if (dto.getRateLimitEnabled() != null) {
            entity.setRateLimitEnabled(dto.getRateLimitEnabled());
        }
        if (dto.getRateLimitRequestsPerMinute() != null) {
            entity.setRateLimitRequestsPerMinute(dto.getRateLimitRequestsPerMinute());
        }
        if (dto.getCreatedBy() != null) {
            entity.setCreatedBy(dto.getCreatedBy());
        }
        if (dto.getVersion() != null) {
            entity.setVersion(dto.getVersion());
        }
        if (dto.getIsLatest() != null) {
            entity.setIsLatest(dto.getIsLatest());
        }

        // Update complex fields
        try {
            if (dto.getQueryParameters() != null) {
                entity.setQueryParameters(objectMapper.writeValueAsString(dto.getQueryParameters()));
            }

            if (dto.getPathParameters() != null) {
                entity.setPathParameters(objectMapper.writeValueAsString(dto.getPathParameters()));
            }

            if (dto.getRequestHeaders() != null) {
                entity.setRequestHeaders(objectMapper.writeValueAsString(dto.getRequestHeaders()));
            }

        } catch (JsonProcessingException e) {
            log.error("Failed to serialize JSON fields during update: {}", e.getMessage());
            throw new RuntimeException("Failed to update endpoint configuration", e);
        }
    }

    /**
     * Create minimal DTO for listing purposes (without complex fields)
     */
    public DynamicEndpointDto toListDto(DynamicEndpoint entity) {
        if (entity == null) {
            return null;
        }

        return DynamicEndpointDto.builder()
                .id(entity.getId())
                .endpointName(entity.getEndpointName())
                .uri(entity.getUri())
                .httpMethod(entity.getHttpMethod())
                .description(entity.getDescription())
                .databaseConnectionId(entity.getDatabaseConnectionId())
                .status(entity.getStatus())
                .cacheEnabled(entity.getCacheEnabled())
                .rateLimitEnabled(entity.getRateLimitEnabled())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .version(entity.getVersion())
                .isLatest(entity.getIsLatest())
                .build();
    }
}