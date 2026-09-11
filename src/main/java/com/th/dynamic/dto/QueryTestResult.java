package com.th.dynamic.dto;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * DTO representing the result of a query test
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QueryTestResult {

    /**
     * Whether the query execution was successful
     */
    private Boolean success;

    /**
     * Query execution result data (for SELECT queries)
     */
    private List<Map<String, Object>> data;

    /**
     * Number of rows affected (for INSERT/UPDATE/DELETE)
     */
    private Integer affectedRows;

    /**
     * Query execution time in milliseconds
     */
    private Long executionTimeMs;

    /**
     * Error message if query failed
     */
    private String errorMessage;

    /**
     * SQL error code (if applicable)
     */
    private String sqlState;

    /**
     * Vendor-specific error code
     */
    private Integer errorCode;

    /**
     * Column metadata information
     */
    private List<ColumnMetadata> columnMetadata;

    /**
     * Query execution plan (if requested and supported)
     */
    private String executionPlan;

    /**
     * Additional execution statistics
     */
    private QueryStatistics statistics;

    /**
     * Warnings generated during query execution
     */
    private List<String> warnings;

    /**
     * Timestamp when the query was executed
     */
    private LocalDateTime executedAt;

    /**
     * Whether the result was truncated due to maxRows limit
     */
    private Boolean resultTruncated;

    /**
     * Total number of rows in the result set (before truncation)
     */
    private Long totalRows;

    /**
     * Query type (SELECT, INSERT, UPDATE, DELETE, etc.)
     */
    private String queryType;

    /**
     * Column metadata for query results
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ColumnMetadata {
        private String name;
        private String type;
        private Integer size;
        private Boolean nullable;
        private Integer precision;
        private Integer scale;
    }

    /**
     * Query execution statistics
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QueryStatistics {
        private Long parseTimeMs;
        private Long optimizationTimeMs;
        private Long executionTimeMs;
        private Long fetchTimeMs;
        private Integer rowsRead;
        private Integer rowsReturned;
        private Long memoryUsed;
        private Integer ioOperations;
    }
}