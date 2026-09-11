package com.th.dynamic.utils;

import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.util.HashMap;
import java.util.Map;

/**
 * Utility class for database operations
 */
@UtilityClass
@Slf4j
public class DatabaseUtils {

    /**
     * Map SQL types to human-readable names
     */
    private static final Map<Integer, String> SQL_TYPE_NAMES = new HashMap<>();

    static {
        SQL_TYPE_NAMES.put(Types.VARCHAR, "VARCHAR");
        SQL_TYPE_NAMES.put(Types.CHAR, "CHAR");
        SQL_TYPE_NAMES.put(Types.LONGVARCHAR, "LONGVARCHAR");
        SQL_TYPE_NAMES.put(Types.NVARCHAR, "NVARCHAR");
        SQL_TYPE_NAMES.put(Types.NCHAR, "NCHAR");
        SQL_TYPE_NAMES.put(Types.LONGNVARCHAR, "LONGNVARCHAR");
        SQL_TYPE_NAMES.put(Types.INTEGER, "INTEGER");
        SQL_TYPE_NAMES.put(Types.BIGINT, "BIGINT");
        SQL_TYPE_NAMES.put(Types.SMALLINT, "SMALLINT");
        SQL_TYPE_NAMES.put(Types.TINYINT, "TINYINT");
        SQL_TYPE_NAMES.put(Types.DECIMAL, "DECIMAL");
        SQL_TYPE_NAMES.put(Types.NUMERIC, "NUMERIC");
        SQL_TYPE_NAMES.put(Types.FLOAT, "FLOAT");
        SQL_TYPE_NAMES.put(Types.DOUBLE, "DOUBLE");
        SQL_TYPE_NAMES.put(Types.REAL, "REAL");
        SQL_TYPE_NAMES.put(Types.DATE, "DATE");
        SQL_TYPE_NAMES.put(Types.TIME, "TIME");
        SQL_TYPE_NAMES.put(Types.TIMESTAMP, "TIMESTAMP");
        SQL_TYPE_NAMES.put(Types.BOOLEAN, "BOOLEAN");
        SQL_TYPE_NAMES.put(Types.BIT, "BIT");
        SQL_TYPE_NAMES.put(Types.BINARY, "BINARY");
        SQL_TYPE_NAMES.put(Types.VARBINARY, "VARBINARY");
        SQL_TYPE_NAMES.put(Types.LONGVARBINARY, "LONGVARBINARY");
        SQL_TYPE_NAMES.put(Types.BLOB, "BLOB");
        SQL_TYPE_NAMES.put(Types.CLOB, "CLOB");
        SQL_TYPE_NAMES.put(Types.NCLOB, "NCLOB");
        SQL_TYPE_NAMES.put(Types.ARRAY, "ARRAY");
        SQL_TYPE_NAMES.put(Types.STRUCT, "STRUCT");
        SQL_TYPE_NAMES.put(Types.REF, "REF");
        SQL_TYPE_NAMES.put(Types.JAVA_OBJECT, "JAVA_OBJECT");
        SQL_TYPE_NAMES.put(Types.ROWID, "ROWID");
        SQL_TYPE_NAMES.put(Types.SQLXML, "SQLXML");
    }

    /**
     * Get human-readable SQL type name
     */
    public static String getSqlTypeName(int sqlType) {
        return SQL_TYPE_NAMES.getOrDefault(sqlType, "UNKNOWN(" + sqlType + ")");
    }

    /**
     * Safely get column metadata
     */
    public static String safeGetColumnMetadata(ResultSetMetaData metaData, int columnIndex,
                                               String methodName, String defaultValue) {
        try {
            switch (methodName.toLowerCase()) {
                case "columnname":
                    return metaData.getColumnName(columnIndex);
                case "columnlabel":
                    return metaData.getColumnLabel(columnIndex);
                case "columntypename":
                    return metaData.getColumnTypeName(columnIndex);
                case "schemaname":
                    return metaData.getSchemaName(columnIndex);
                case "tablename":
                    return metaData.getTableName(columnIndex);
                case "catalogname":
                    return metaData.getCatalogName(columnIndex);
                default:
                    return defaultValue;
            }
        } catch (SQLException e) {
            log.debug("Error getting column metadata {}: {}", methodName, e.getMessage());
            return defaultValue;
        }
    }

    /**
     * Safely get integer metadata
     */
    public static Integer safeGetIntMetadata(ResultSetMetaData metaData, int columnIndex,
                                             String methodName, Integer defaultValue) {
        try {
            switch (methodName.toLowerCase()) {
                case "columntype":
                    return metaData.getColumnType(columnIndex);
                case "columnsize":
                    return metaData.getColumnDisplaySize(columnIndex);
                case "precision":
                    return metaData.getPrecision(columnIndex);
                case "scale":
                    return metaData.getScale(columnIndex);
                default:
                    return defaultValue;
            }
        } catch (SQLException e) {
            log.debug("Error getting integer metadata {}: {}", methodName, e.getMessage());
            return defaultValue;
        }
    }

    /**
     * Check if SQL type is numeric
     */
    public static boolean isNumericType(int sqlType) {
        return sqlType == Types.INTEGER || sqlType == Types.BIGINT ||
                sqlType == Types.SMALLINT || sqlType == Types.TINYINT ||
                sqlType == Types.DECIMAL || sqlType == Types.NUMERIC ||
                sqlType == Types.FLOAT || sqlType == Types.DOUBLE ||
                sqlType == Types.REAL;
    }

    /**
     * Check if SQL type is string/text
     */
    public static boolean isTextType(int sqlType) {
        return sqlType == Types.VARCHAR || sqlType == Types.CHAR ||
                sqlType == Types.LONGVARCHAR || sqlType == Types.NVARCHAR ||
                sqlType == Types.NCHAR || sqlType == Types.LONGNVARCHAR ||
                sqlType == Types.CLOB || sqlType == Types.NCLOB;
    }

    /**
     * Check if SQL type is date/time
     */
    public static boolean isDateTimeType(int sqlType) {
        return sqlType == Types.DATE || sqlType == Types.TIME ||
                sqlType == Types.TIMESTAMP;
    }

    /**
     * Check if SQL type is binary
     */
    public static boolean isBinaryType(int sqlType) {
        return sqlType == Types.BINARY || sqlType == Types.VARBINARY ||
                sqlType == Types.LONGVARBINARY || sqlType == Types.BLOB;
    }

    /**
     * Quote identifier for different database types
     */
    public static String quoteIdentifier(String identifier, String databaseType) {
        if (identifier == null) {
            return null;
        }

        switch (databaseType.toUpperCase()) {
            case "MYSQL":
                return "`" + identifier + "`";
            case "POSTGRESQL":
            case "H2":
            case "ORACLE":
                return "\"" + identifier + "\"";
            case "SQLSERVER":
                return "[" + identifier + "]";
            default:
                return "\"" + identifier + "\""; // Default to standard SQL quotes
        }
    }

    /**
     * Escape string value for SQL injection prevention
     */
    public static String escapeStringValue(String value) {
        if (value == null) {
            return "NULL";
        }
        return "'" + value.replace("'", "''") + "'";
    }

    /**
     * Get database product name from JDBC URL
     */
    public static String getDatabaseProductFromUrl(String jdbcUrl) {
        if (jdbcUrl == null) {
            return "UNKNOWN";
        }

        String url = jdbcUrl.toLowerCase();
        if (url.contains("postgresql")) {
            return "POSTGRESQL";
        } else if (url.contains("mysql")) {
            return "MYSQL";
        } else if (url.contains("sqlserver")) {
            return "SQLSERVER";
        } else if (url.contains("oracle")) {
            return "ORACLE";
        } else if (url.contains("h2")) {
            return "H2";
        } else if (url.contains("sqlite")) {
            return "SQLITE";
        } else {
            return "UNKNOWN";
        }
    }
}