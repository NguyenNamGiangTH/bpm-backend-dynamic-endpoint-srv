package com.th.dynamic.dto;

import com.th.dynamic.entity.DatabaseConnection;
import jakarta.validation.constraints.*;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateDatabaseConnectionRequest {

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

    @NotBlank(message = "Password is required")
    private String password;

    @Min(value = 1, message = "Max pool size must be at least 1")
    @Max(value = 100, message = "Max pool size must not exceed 100")
    private Integer maxPoolSize = 10;

    @Min(value = 1, message = "Min idle must be at least 1")
    private Integer minIdle = 2;

    @Min(value = 1000, message = "Connection timeout must be at least 1000ms")
    private Long connectionTimeout = 30000L;

    private String testQuery;

    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    private String description;
}