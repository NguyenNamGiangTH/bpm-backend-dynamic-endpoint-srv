package com.th.dynamic.dto;

import lombok.*;

import java.util.List;

/**
 * DTO representing a database table with its metadata
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DatabaseTable {

    /**
     * Name of the table
     */
    private String tableName;

    /**
     * Schema name (nullable for databases that don't use schemas)
     */
    private String schemaName;

    /**
     * Table type (TABLE, VIEW, SYSTEM TABLE, etc.)
     */
    private String tableType;

    /**
     * Table comments/description
     */
    private String remarks;

    /**
     * Number of rows in the table (estimated)
     */
    private Long rowCount;

    /**
     * Number of columns in the table
     */
    private Integer columnCount;

    /**
     * Size of the table in bytes
     */
    private Long tableSizeBytes;

    /**
     * List of primary key columns
     */
    private List<String> primaryKeyColumns;

    /**
     * Whether the table has foreign keys
     */
    private Boolean hasForeignKeys;

    /**
     * Whether the table has indexes
     */
    private Boolean hasIndexes;

    /**
     * Database-specific catalog name
     */
    private String catalogName;
}