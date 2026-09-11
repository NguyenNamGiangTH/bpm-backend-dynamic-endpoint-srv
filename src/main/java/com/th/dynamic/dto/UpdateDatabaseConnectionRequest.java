package com.th.dynamic.dto;

import com.th.dynamic.entity.DatabaseConnection;
import jakarta.validation.constraints.*;
import lombok.*;

/**
 * DTO for updating database connection
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateDatabaseConnectionRequest {

    @NotBlank(message = "Connection name is required")
    @Size(max = 100, message = "Connection name must not exceed 100 characters")
    private String connectionName;

    @NotNull(message = "Database type is required")
    private DatabaseConnection.DatabaseType databaseType;

    @NotBlank(message = "JDBC URL is required")
    @Size(max = 500, message = "JDBC URL must not exceed 500 characters")
    private String jdbcUrl;

    @NotBlank(message = "Username is required")
    @Size(max = 100, message = "Username must not exceed 100 characters")
    private String username;

    @Size(max = 255, message = "Password must not exceed 255 characters")
    private String password; // Optional for updates

    @Min(value = 1, message = "Maximum pool size must be at least 1")
    @Max(value = 100, message = "Maximum pool size must not exceed 100")
    @Builder.Default
    private Integer maxPoolSize = 10;

    @Min(value = 0, message = "Minimum idle must be at least 0")
    @Max(value = 50, message = "Minimum idle must not exceed 50")
    @Builder.Default
    private Integer minIdle = 5;

    @Min(value = 1000, message = "Connection timeout must be at least 1000ms")
    @Max(value = 300000, message = "Connection timeout must not exceed 300000ms")
    @Builder.Default
    private Long connectionTimeout = 30000L;

    @Size(max = 200, message = "Test query must not exceed 200 characters")
    private String testQuery;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;
}