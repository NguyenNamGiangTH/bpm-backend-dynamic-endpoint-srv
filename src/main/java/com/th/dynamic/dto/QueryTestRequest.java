package com.th.dynamic.dto;

import com.th.dynamic.validation.ValidSqlQuery;
import lombok.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;

import java.util.Map;

/**
 * DTO for testing SQL queries against a database connection
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QueryTestRequest {

    /**
     * SQL query to test
     */
    @NotBlank(message = "SQL query is required")
    @ValidSqlQuery(maxLength = 10000, message = "Invalid SQL query")
    private String sqlQuery;

    /**
     * Query parameters for parameterized queries
     * Key: parameter name, Value: parameter value
     */
    private Map<String, Object> parameters;

    /**
     * Maximum number of rows to return (for SELECT queries)
     * Default: 100, Max: 1000
     */
    @Min(value = 1, message = "Maximum rows must be at least 1")
    @Max(value = 1000, message = "Maximum rows must not exceed 1000")
    @Builder.Default
    private Integer maxRows = 100;

    /**
     * Query timeout in seconds
     * Default: 30 seconds, Max: 300 seconds (5 minutes)
     */
    @Min(value = 1, message = "Timeout must be at least 1 second")
    @Max(value = 300, message = "Timeout must not exceed 300 seconds")
    @Builder.Default
    private Integer timeoutSeconds = 30;

    /**
     * Whether to analyze the query execution plan
     * Only supported by some databases (PostgreSQL, Oracle, SQL Server)
     */
    @Builder.Default
    private Boolean includeExecutionPlan = false;

    /**
     * Whether to return column metadata
     */
    @Builder.Default
    private Boolean includeColumnMetadata = true;

    /**
     * Whether to validate the query syntax only (dry run)
     */
    @Builder.Default
    private Boolean validateOnly = false;
}