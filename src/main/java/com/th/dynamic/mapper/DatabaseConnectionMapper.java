package com.th.dynamic.mapper;

import com.th.dynamic.dto.DatabaseConnectionDto;
import com.th.dynamic.entity.DatabaseConnection;
import org.springframework.stereotype.Component;

/**
 * Mapper class for converting between DatabaseConnection entity and DTO
 */
@Component
public class DatabaseConnectionMapper {

    /**
     * Convert DatabaseConnection entity to DTO
     */
    public DatabaseConnectionDto toDto(DatabaseConnection entity) {
        if (entity == null) {
            return null;
        }

        return DatabaseConnectionDto.builder()
                .id(entity.getId())
                .connectionName(entity.getConnectionName())
                .databaseType(entity.getDatabaseType())
                .jdbcUrl(entity.getJdbcUrl())
                .username(entity.getUsername())
                // Do not expose password in DTO for security reasons
                .maxPoolSize(entity.getMaxPoolSize())
                .minIdle(entity.getMinIdle())
                .connectionTimeout(entity.getConnectionTimeout())
                .status(entity.getStatus())
                .testQuery(entity.getTestQuery())
                .description(entity.getDescription())
                .createdAt(entity.getCreatedAt())
                .updatedAt(entity.getUpdatedAt())
                .createdBy(entity.getCreatedBy())
                .lastTestedAt(entity.getLastTestedAt())
                .lastTestResult(entity.getLastTestResult())
                .build();
    }

    /**
     * Convert DTO to DatabaseConnection entity
     */
    public DatabaseConnection toEntity(DatabaseConnectionDto dto) {
        if (dto == null) {
            return null;
        }

        return DatabaseConnection.builder()
                .id(dto.getId())
                .connectionName(dto.getConnectionName())
                .databaseType(dto.getDatabaseType())
                .jdbcUrl(dto.getJdbcUrl())
                .username(dto.getUsername())
                .maxPoolSize(dto.getMaxPoolSize())
                .minIdle(dto.getMinIdle())
                .connectionTimeout(dto.getConnectionTimeout())
                .status(dto.getStatus())
                .testQuery(dto.getTestQuery())
                .description(dto.getDescription())
                .createdAt(dto.getCreatedAt())
                .updatedAt(dto.getUpdatedAt())
                .createdBy(dto.getCreatedBy())
                .lastTestedAt(dto.getLastTestedAt())
                .lastTestResult(dto.getLastTestResult())
                .build();
    }

    /**
     * Update existing entity with DTO data
     */
    public void updateEntityFromDto(DatabaseConnectionDto dto, DatabaseConnection entity) {
        if (dto == null || entity == null) {
            return;
        }

        if (dto.getConnectionName() != null) {
            entity.setConnectionName(dto.getConnectionName());
        }
        if (dto.getDatabaseType() != null) {
            entity.setDatabaseType(dto.getDatabaseType());
        }
        if (dto.getJdbcUrl() != null) {
            entity.setJdbcUrl(dto.getJdbcUrl());
        }
        if (dto.getUsername() != null) {
            entity.setUsername(dto.getUsername());
        }
        if (dto.getMaxPoolSize() != null) {
            entity.setMaxPoolSize(dto.getMaxPoolSize());
        }
        if (dto.getMinIdle() != null) {
            entity.setMinIdle(dto.getMinIdle());
        }
        if (dto.getConnectionTimeout() != null) {
            entity.setConnectionTimeout(dto.getConnectionTimeout());
        }
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        if (dto.getTestQuery() != null) {
            entity.setTestQuery(dto.getTestQuery());
        }
        if (dto.getDescription() != null) {
            entity.setDescription(dto.getDescription());
        }
        if (dto.getCreatedBy() != null) {
            entity.setCreatedBy(dto.getCreatedBy());
        }
    }
}
