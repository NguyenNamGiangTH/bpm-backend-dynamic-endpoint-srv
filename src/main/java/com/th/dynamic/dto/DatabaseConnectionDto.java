package com.th.dynamic.dto;

import com.th.dynamic.entity.DatabaseConnection;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DatabaseConnectionDto {
    private UUID id;
    private String connectionName;
    private DatabaseConnection.DatabaseType databaseType;
    private String jdbcUrl;
    private String username;
    private Integer maxPoolSize;
    private Integer minIdle;
    private Long connectionTimeout;
    private DatabaseConnection.ConnectionStatus status;
    private String testQuery;
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String createdBy;
    private LocalDateTime lastTestedAt;
    private String lastTestResult;
}