package com.th.dynamic.dto;

import lombok.*;

/**
 * DTO representing a database column with its metadata
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DatabaseColumn {

    /**
     * Name of the column
     */
    private String columnName;

    /**
     * Data type of the column (VARCHAR, INTEGER, etc.)
     */
    private String dataType;

    /**
     * SQL type code (from java.sql.Types)
     */
    private Integer sqlType;

    /**
     * Column size/length
     */
    private Integer columnSize;

    /**
     * Number of decimal digits for numeric types
     */
    private Integer decimalDigits;

    /**
     * Whether the column allows NULL values
     */
    private Boolean nullable;

    /**
     * Default value of the column
     */
    private String defaultValue;

    /**
     * Column comments/description
     */
    private String remarks;

    /**
     * Position of the column in the table (1-based)
     */
    private Integer ordinalPosition;

    /**
     * Whether the column is part of the primary key
     */
    private Boolean isPrimaryKey;

    /**
     * Whether the column is auto-increment
     */
    private Boolean isAutoIncrement;

    /**
     * Whether the column is a foreign key
     */
    private Boolean isForeignKey;

    /**
     * Referenced table name (if foreign key)
     */
    private String referencedTable;

    /**
     * Referenced column name (if foreign key)
     */
    private String referencedColumn;

    /**
     * Whether the column has an index
     */
    private Boolean isIndexed;

    /**
     * Type name as returned by the database
     */
    private String typeName;
}