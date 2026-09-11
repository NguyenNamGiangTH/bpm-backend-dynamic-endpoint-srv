package com.th.dynamic.dto;

import com.th.dynamic.entity.DatabaseConnection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
@Schema(description = "Test connection request without saving to database")
public class TestConnectionRequest {

    @NotBlank(message = "Connection name is required")
    @Schema(description = "Connection name for testing", example = "test-mysql-connection")
    private String connectionName;

    @NotNull(message = "Database type is required")
    @Schema(description = "Database type", example = "MYSQL")
    private DatabaseConnection.DatabaseType databaseType;

    @Schema(description = "Database host", example = "localhost")
    private String host;

    @Schema(description = "Database port", example = "3306")
    private Integer port;

    @Schema(description = "Database name", example = "testdb")
    private String databaseName;

    @NotBlank(message = "Username is required")
    @Schema(description = "Database username", example = "root")
    private String username;

    @Schema(description = "Database password")
    private String password;

    @Schema(description = "Custom JDBC URL (optional)")
    private String jdbcUrl;

    @Schema(description = "Custom driver class name (optional)")
    private String driverClassName;

    @Schema(description = "Custom test query (optional)")
    private String testQuery;

    @Schema(description = "Maximum pool size", example = "10")
    private Integer maxPoolSize = 10;

    @Schema(description = "Minimum idle connections", example = "2")
    private Integer minIdle = 2;

    @Schema(description = "Connection timeout in ms", example = "30000")
    private Long connectionTimeout = 30000L;
}