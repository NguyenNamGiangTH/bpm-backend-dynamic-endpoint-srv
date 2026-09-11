package com.th.dynamic.service;

import com.th.dynamic.dto.*;
import com.th.dynamic.entity.DatabaseConnection;
import com.th.dynamic.exception.DatabaseConnectionException;
import com.th.dynamic.exception.EntityNotFoundException;
import com.th.dynamic.repository.DatabaseConnectionRepository;
import com.th.dynamic.utils.DatabasePasswordEncoder;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Service for database schema inspection and query testing
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DatabaseSchemaService {

    private final DatabaseConnectionRepository connectionRepository;
    private final DatabasePasswordEncoder passwordEncoder;

    /**
     * Get all tables from a database connection
     */
    public List<DatabaseTable> getTables(UUID connectionId) {
        log.info("Getting tables for database connection: {}", connectionId);

        DatabaseConnection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Database connection not found: " + connectionId));

        List<DatabaseTable> tables = new ArrayList<>();

        try (HikariDataSource dataSource = createDataSource(connection)) {
            try (Connection conn = dataSource.getConnection()) {
                DatabaseMetaData metaData = conn.getMetaData();

                // Get tables from all schemas
                try (ResultSet rs = metaData.getTables(null, null, "%", new String[]{"TABLE", "VIEW"})) {
                    while (rs.next()) {
                        DatabaseTable table = DatabaseTable.builder()
                                .tableName(rs.getString("TABLE_NAME"))
                                .schemaName(rs.getString("TABLE_SCHEM"))
                                .tableType(rs.getString("TABLE_TYPE"))
                                .remarks(rs.getString("REMARKS"))
                                .catalogName(rs.getString("TABLE_CAT"))
                                .build();

                        // Enrich with additional metadata
                        enrichTableMetadata(table, conn, metaData);
                        tables.add(table);
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error getting tables for connection {}: {}", connectionId, e.getMessage(), e);
            throw new RuntimeException("Failed to retrieve database tables", e);
        }

        log.info("Retrieved {} tables for connection {}", tables.size(), connectionId);
        return tables;
    }

    /**
     * Get columns for a specific table
     */
    public List<DatabaseColumn> getColumns(UUID connectionId, String tableName) {
        log.info("Getting columns for table '{}' in connection: {}", tableName, connectionId);

        DatabaseConnection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Database connection not found: " + connectionId));

        List<DatabaseColumn> columns = new ArrayList<>();

        try (HikariDataSource dataSource = createDataSource(connection)) {
            try (Connection conn = dataSource.getConnection()) {
                DatabaseMetaData metaData = conn.getMetaData();

                // Get column information
                try (ResultSet rs = metaData.getColumns(null, null, tableName, "%")) {
                    while (rs.next()) {
                        DatabaseColumn column = DatabaseColumn.builder()
                                .columnName(rs.getString("COLUMN_NAME"))
                                .dataType(rs.getString("TYPE_NAME"))
                                .sqlType(rs.getInt("DATA_TYPE"))
                                .columnSize(rs.getInt("COLUMN_SIZE"))
                                .decimalDigits(rs.getInt("DECIMAL_DIGITS"))
                                .nullable("YES".equals(rs.getString("IS_NULLABLE")))
                                .defaultValue(rs.getString("COLUMN_DEF"))
                                .remarks(rs.getString("REMARKS"))
                                .ordinalPosition(rs.getInt("ORDINAL_POSITION"))
                                .isAutoIncrement("YES".equals(rs.getString("IS_AUTOINCREMENT")))
                                .typeName(rs.getString("TYPE_NAME"))
                                .build();

                        columns.add(column);
                    }
                }

                // Enrich with primary key, foreign key, and index information
                enrichColumnMetadata(columns, tableName, conn, metaData);

            }
        } catch (Exception e) {
            log.error("Error getting columns for table '{}' in connection {}: {}",
                    tableName, connectionId, e.getMessage(), e);
            throw new RuntimeException("Failed to retrieve table columns", e);
        }

        log.info("Retrieved {} columns for table '{}' in connection {}",
                columns.size(), tableName, connectionId);
        return columns;
    }

    /**
     * Test a SQL query against a database connection
     */
    public QueryTestResult testQuery(UUID connectionId, QueryTestRequest request) {
        log.info("Testing query for connection: {}", connectionId);

        DatabaseConnection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Database connection not found: " + connectionId));

        QueryTestResult.QueryTestResultBuilder resultBuilder = QueryTestResult.builder()
                .executedAt(LocalDateTime.now());

        long startTime = System.currentTimeMillis();

        try (HikariDataSource dataSource = createDataSource(connection)) {
            try (Connection conn = dataSource.getConnection()) {

                // Set query timeout
                conn.setNetworkTimeout(null, request.getTimeoutSeconds() * 1000);

                if (request.getValidateOnly()) {
                    // Just validate syntax
                    validateQuerySyntax(conn, request.getSqlQuery());
                    resultBuilder.success(true)
                            .queryType("VALIDATION")
                            .executionTimeMs(System.currentTimeMillis() - startTime);
                } else {
                    // Execute the query
                    executeQuery(conn, request, resultBuilder, startTime);
                }

            }
        } catch (Exception e) {
            log.error("Error testing query for connection {}: {}", connectionId, e.getMessage(), e);
            resultBuilder.success(false)
                    .errorMessage(e.getMessage())
                    .executionTimeMs(System.currentTimeMillis() - startTime);

            if (e instanceof SQLException) {
                SQLException sqlEx = (SQLException) e;
                resultBuilder.sqlState(sqlEx.getSQLState())
                        .errorCode(sqlEx.getErrorCode());
            }
        }

        return resultBuilder.build();
    }

    /**
     * Create HikariDataSource for database connection
     */
    private HikariDataSource createDataSource(DatabaseConnection connection) {
        log.info("Creating datasource for connection: {} ({})",
                connection.getConnectionName(), connection.getDatabaseType());

        try {
            HikariConfig config = new HikariConfig();

            // Validate driver class
            String driverClassName = connection.getDriverClassName();
            if (driverClassName == null || driverClassName.trim().isEmpty()) {
                driverClassName = connection.getDatabaseType().getDefaultDriverClass();
                log.info("Using default driver class: {}", driverClassName);
            }

            // Test driver availability
            try {
                Class.forName(driverClassName);
                log.info("Driver class loaded successfully: {}", driverClassName);
            } catch (ClassNotFoundException e) {
                log.error("Driver class not found: {}. Make sure the JDBC driver is in classpath.", driverClassName);
                throw new RuntimeException("JDBC Driver not found: " + driverClassName +
                        ". Please add the appropriate JDBC driver dependency to your project.", e);
            }

            config.setDriverClassName(driverClassName);
            config.setJdbcUrl(connection.getJdbcUrl());
            config.setUsername(connection.getUsername());

            // Decrypt password
            String password = passwordEncoder.decode(connection.getEncryptedPassword());
            config.setPassword(password);

            // Pool settings
            config.setMaximumPoolSize(connection.getMaxPoolSize() != null ? connection.getMaxPoolSize() : 10);
            config.setMinimumIdle(connection.getMinIdle() != null ? connection.getMinIdle() : 2);
            config.setConnectionTimeout(connection.getConnectionTimeout() != null ? connection.getConnectionTimeout() : 30000);

            // Test query
            String testQuery = connection.getTestQuery();
            if (testQuery == null || testQuery.trim().isEmpty()) {
                testQuery = connection.getDatabaseType().getDefaultTestQuery();
            }
            config.setConnectionTestQuery(testQuery);

            // Pool name
            config.setPoolName("DynamicPool-" + connection.getConnectionName());

            // Additional optimizations
            config.setLeakDetectionThreshold(60000); // 60 seconds
            config.setIdleTimeout(600000); // 10 minutes
            config.setMaxLifetime(1800000); // 30 minutes

            return new HikariDataSource(config);

        } catch (Exception e) {
            log.error("Failed to create datasource for connection {}: {}",
                    connection.getConnectionName(), e.getMessage(), e);
            throw new RuntimeException("Failed to get driver instance for jdbcUrl=" +
                    connection.getJdbcUrl(), e);
        }
    }

    /**
     * Get decrypted password for database connection
     */
    private String getDecryptedPassword(UUID connectionId) {
        DatabaseConnection entity = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new EntityNotFoundException("Connection not found: " + connectionId));

        String encryptedPassword = null;

        // Try to get encrypted password from the appropriate field
        if (entity.getEncryptedPassword() != null && !entity.getEncryptedPassword().trim().isEmpty()) {
            encryptedPassword = entity.getEncryptedPassword();
        } else if (hasPasswordField(entity)) {
            // Fallback to password field if available (for backwards compatibility)
            encryptedPassword = getPasswordField(entity);
        }

        if (encryptedPassword == null || encryptedPassword.trim().isEmpty()) {
            throw new IllegalStateException("No encrypted password found for connection: " + connectionId);
        }

        try {
            return passwordEncoder.decode(encryptedPassword);
        } catch (Exception e) {
            log.error("Failed to decrypt password for connection: {}", connectionId, e);
            throw new RuntimeException("Failed to decrypt database password", e);
        }
    }

    /**
     * Check if entity has password field (using reflection for backwards compatibility)
     */
    private boolean hasPasswordField(DatabaseConnection entity) {
        try {
            return entity.getClass().getMethod("getPassword") != null;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /**
     * Get password field value using reflection
     */
    private String getPasswordField(DatabaseConnection entity) {
        try {
            return (String) entity.getClass().getMethod("getPassword").invoke(entity);
        } catch (Exception e) {
            log.debug("Could not access password field: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Enrich table metadata with additional information
     */
    private void enrichTableMetadata(DatabaseTable table, Connection conn, DatabaseMetaData metaData) {
        try {
            // Get primary keys
            List<String> primaryKeys = new ArrayList<>();
            try (ResultSet pkRs = metaData.getPrimaryKeys(null, table.getSchemaName(), table.getTableName())) {
                while (pkRs.next()) {
                    primaryKeys.add(pkRs.getString("COLUMN_NAME"));
                }
            }
            table.setPrimaryKeyColumns(primaryKeys);

            // Check for foreign keys
            try (ResultSet fkRs = metaData.getImportedKeys(null, table.getSchemaName(), table.getTableName())) {
                table.setHasForeignKeys(fkRs.next());
            }

            // Check for indexes
            try (ResultSet idxRs = metaData.getIndexInfo(null, table.getSchemaName(), table.getTableName(), false, false)) {
                table.setHasIndexes(idxRs.next());
            }

            // Get row count (approximate)
            try (Statement stmt = conn.createStatement()) {
                String countQuery = String.format("SELECT COUNT(*) FROM %s",
                        quoteName(table.getTableName()));
                try (ResultSet countRs = stmt.executeQuery(countQuery)) {
                    if (countRs.next()) {
                        table.setRowCount(countRs.getLong(1));
                    }
                }
            } catch (SQLException e) {
                // Row count is optional, ignore errors
                log.debug("Could not get row count for table {}: {}", table.getTableName(), e.getMessage());
            }

        } catch (SQLException e) {
            log.warn("Error enriching metadata for table {}: {}", table.getTableName(), e.getMessage());
        }
    }

    /**
     * Enrich column metadata with primary key, foreign key, and index information
     */
    private void enrichColumnMetadata(List<DatabaseColumn> columns, String tableName,
                                      Connection conn, DatabaseMetaData metaData) {
        try {
            // Create maps for quick lookup
            Map<String, DatabaseColumn> columnMap = new HashMap<>();
            for (DatabaseColumn column : columns) {
                columnMap.put(column.getColumnName(), column);
            }

            // Mark primary key columns
            try (ResultSet pkRs = metaData.getPrimaryKeys(null, null, tableName)) {
                while (pkRs.next()) {
                    String columnName = pkRs.getString("COLUMN_NAME");
                    DatabaseColumn column = columnMap.get(columnName);
                    if (column != null) {
                        column.setIsPrimaryKey(true);
                    }
                }
            }

            // Mark foreign key columns
            try (ResultSet fkRs = metaData.getImportedKeys(null, null, tableName)) {
                while (fkRs.next()) {
                    String columnName = fkRs.getString("FKCOLUMN_NAME");
                    String refTable = fkRs.getString("PKTABLE_NAME");
                    String refColumn = fkRs.getString("PKCOLUMN_NAME");

                    DatabaseColumn column = columnMap.get(columnName);
                    if (column != null) {
                        column.setIsForeignKey(true);
                        column.setReferencedTable(refTable);
                        column.setReferencedColumn(refColumn);
                    }
                }
            }

            // Mark indexed columns
            Set<String> indexedColumns = new HashSet<>();
            try (ResultSet idxRs = metaData.getIndexInfo(null, null, tableName, false, false)) {
                while (idxRs.next()) {
                    String columnName = idxRs.getString("COLUMN_NAME");
                    if (columnName != null) {
                        indexedColumns.add(columnName);
                    }
                }
            }

            // Update indexed flag
            for (DatabaseColumn column : columns) {
                column.setIsIndexed(indexedColumns.contains(column.getColumnName()));
            }

        } catch (SQLException e) {
            log.warn("Error enriching column metadata for table {}: {}", tableName, e.getMessage());
        }
    }

    /**
     * Validate query syntax without executing
     */
    private void validateQuerySyntax(Connection conn, String sqlQuery) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(sqlQuery)) {
            stmt.getMetaData(); // This will validate syntax for most databases
        }
    }

    /**
     * Execute query and populate result
     */
    private void executeQuery(Connection conn, QueryTestRequest request,
                              QueryTestResult.QueryTestResultBuilder resultBuilder, long startTime) throws SQLException {

        String sql = processParameters(request.getSqlQuery(), request.getParameters());
        String queryType = determineQueryType(sql);

        resultBuilder.queryType(queryType);

        try (PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setMaxRows(request.getMaxRows());
            stmt.setQueryTimeout(request.getTimeoutSeconds());

            if ("SELECT".equals(queryType) || sql.trim().toUpperCase().startsWith("WITH")) {
                executeSelectQuery(stmt, request, resultBuilder);
            } else {
                executeModifyQuery(stmt, resultBuilder);
            }

            resultBuilder.success(true)
                    .executionTimeMs(System.currentTimeMillis() - startTime);
        }
    }

    /**
     * Execute SELECT query
     */
    private void executeSelectQuery(PreparedStatement stmt, QueryTestRequest request,
                                    QueryTestResult.QueryTestResultBuilder resultBuilder) throws SQLException {

        try (ResultSet rs = stmt.executeQuery()) {
            ResultSetMetaData metaData = rs.getMetaData();
            int columnCount = metaData.getColumnCount();

            // Build column metadata if requested
            if (request.getIncludeColumnMetadata()) {
                List<QueryTestResult.ColumnMetadata> columnMetadata = new ArrayList<>();
                for (int i = 1; i <= columnCount; i++) {
                    QueryTestResult.ColumnMetadata colMeta = QueryTestResult.ColumnMetadata.builder()
                            .name(metaData.getColumnLabel(i))
                            .type(metaData.getColumnTypeName(i))
                            .size(metaData.getColumnDisplaySize(i))
                            .nullable(metaData.isNullable(i) == ResultSetMetaData.columnNullable)
                            .precision(metaData.getPrecision(i))
                            .scale(metaData.getScale(i))
                            .build();
                    columnMetadata.add(colMeta);
                }
                resultBuilder.columnMetadata(columnMetadata);
            }

            // Fetch data
            List<Map<String, Object>> data = new ArrayList<>();
            int rowCount = 0;

            while (rs.next() && rowCount < request.getMaxRows()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= columnCount; i++) {
                    row.put(metaData.getColumnLabel(i), rs.getObject(i));
                }
                data.add(row);
                rowCount++;
            }

            resultBuilder.data(data)
                    .resultTruncated(rowCount == request.getMaxRows())
                    .totalRows((long) rowCount);
        }
    }

    /**
     * Execute modification query (INSERT/UPDATE/DELETE)
     */
    private void executeModifyQuery(PreparedStatement stmt, QueryTestResult.QueryTestResultBuilder resultBuilder)
            throws SQLException {
        int affectedRows = stmt.executeUpdate();
        resultBuilder.affectedRows(affectedRows);
    }

    /**
     * Process SQL parameters
     */
    private String processParameters(String sqlQuery, Map<String, Object> parameters) {
        if (parameters == null || parameters.isEmpty()) {
            return sqlQuery;
        }

        String result = sqlQuery;
        for (Map.Entry<String, Object> param : parameters.entrySet()) {
            String placeholder = ":" + param.getKey();
            String value = param.getValue() != null ? param.getValue().toString() : "NULL";
            result = result.replace(placeholder, "'" + value.replace("'", "''") + "'");
        }

        return result;
    }

    /**
     * Determine query type from SQL
     */
    private String determineQueryType(String sql) {
        String trimmed = sql.trim().toUpperCase();
        if (trimmed.startsWith("SELECT") || trimmed.startsWith("WITH")) {
            return "SELECT";
        } else if (trimmed.startsWith("INSERT")) {
            return "INSERT";
        } else if (trimmed.startsWith("UPDATE")) {
            return "UPDATE";
        } else if (trimmed.startsWith("DELETE")) {
            return "DELETE";
        } else if (trimmed.startsWith("CREATE")) {
            return "CREATE";
        } else if (trimmed.startsWith("DROP")) {
            return "DROP";
        } else if (trimmed.startsWith("ALTER")) {
            return "ALTER";
        } else {
            return "OTHER";
        }
    }

    /**
     * Quote database object names to handle special characters
     */
    private String quoteName(String name) {
        return "\"" + name + "\"";
    }

    /**
     * Get database tables without saving connection
     */
    public List<DatabaseTable> getTablesWithoutSave(TestConnectionRequest request) {
        try {
            // Create temporary DataSource from request
            DataSource tempDataSource = createTemporaryDataSource(request);

            // Get tables using temporary connection
            return getTablesFromDataSource(tempDataSource);

        } catch (Exception e) {
            log.error("Error getting tables without save for connection: {}", request.getConnectionName(), e);
            throw new DatabaseConnectionException("Failed to get tables: " + e.getMessage(), e);
        }
    }

    /**
     * Get table columns without saving connection
     */
    public List<DatabaseColumn> getTableColumnsWithoutSave(TestConnectionRequest request, String tableName) {
        try {
            // Create temporary DataSource from request
            DataSource tempDataSource = createTemporaryDataSource(request);

            // Get columns using temporary connection
            return getColumnsFromDataSource(tempDataSource, tableName);

        } catch (Exception e) {
            log.error("Error getting columns for table '{}' without save: {}", tableName, e);
            throw new DatabaseConnectionException("Failed to get columns for table " + tableName + ": " + e.getMessage(), e);
        }
    }

    /**
     * Create temporary DataSource from TestConnectionRequest
     */
    private DataSource createTemporaryDataSource(TestConnectionRequest request) {
        try {
            HikariConfig config = new HikariConfig();

            // Basic connection properties
            config.setJdbcUrl(request.getJdbcUrl());
            config.setUsername(request.getUsername());
            config.setPassword(request.getPassword());
            config.setDriverClassName(request.getDriverClassName());

            // Connection pool settings - minimal for temporary use
            config.setMaximumPoolSize(2);
            config.setMinimumIdle(1);
            config.setConnectionTimeout(request.getConnectionTimeout() != null ?
                    request.getConnectionTimeout() : 30000);
            config.setIdleTimeout(60000); // 1 minute
            config.setMaxLifetime(300000); // 5 minutes

            // Test query
            if (request.getTestQuery() != null && !request.getTestQuery().trim().isEmpty()) {
                config.setConnectionTestQuery(request.getTestQuery());
            }

            // Pool name for identification
            config.setPoolName("TempPool-" + request.getConnectionName() + "-" + System.currentTimeMillis());

            return new HikariDataSource(config);

        } catch (Exception e) {
            log.error("Error creating temporary DataSource for: {}", request.getConnectionName(), e);
            throw new DatabaseConnectionException("Failed to create temporary connection: " + e.getMessage(), e);
        }
    }

    /**
     * Get tables from DataSource
     */
    private List<DatabaseTable> getTablesFromDataSource(DataSource dataSource) {
        List<DatabaseTable> tables = new ArrayList<>();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            // Get tables (TABLE type only, exclude VIEWs and SYSTEM tables for performance)
            try (ResultSet resultSet = metaData.getTables(null, null, "%", new String[]{"TABLE"})) {
                while (resultSet.next()) {
                    DatabaseTable table = new DatabaseTable();
                    table.setTableName(resultSet.getString("TABLE_NAME"));
                    table.setSchemaName(resultSet.getString("TABLE_SCHEM"));
                    table.setTableType(resultSet.getString("TABLE_TYPE"));
                    table.setRemarks(resultSet.getString("REMARKS"));
                    table.setCatalogName(resultSet.getString("TABLE_CAT"));

                    // Optional: Get row count (can be expensive, skip for performance)
                    // table.setRowCount(getTableRowCount(connection, table.getTableName()));

                    tables.add(table);
                }
            }

        } catch (SQLException e) {
            log.error("Error getting tables from DataSource", e);
            throw new DatabaseConnectionException("Failed to retrieve tables: " + e.getMessage(), e);
        } finally {
            // Close the temporary DataSource if it's HikariDataSource
            if (dataSource instanceof HikariDataSource) {
                ((HikariDataSource) dataSource).close();
            }
        }

        return tables;
    }

    /**
     * Get columns from DataSource for specific table
     */
    private List<DatabaseColumn> getColumnsFromDataSource(DataSource dataSource, String tableName) {
        List<DatabaseColumn> columns = new ArrayList<>();

        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();

            // Get columns for the specified table
            try (ResultSet resultSet = metaData.getColumns(null, null, tableName, "%")) {
                while (resultSet.next()) {
                    DatabaseColumn column = new DatabaseColumn();
                    column.setColumnName(resultSet.getString("COLUMN_NAME"));
                    column.setDataType(resultSet.getString("TYPE_NAME"));
                    column.setColumnSize(resultSet.getInt("COLUMN_SIZE"));
                    column.setNullable(resultSet.getInt("NULLABLE") == DatabaseMetaData.columnNullable);
                    column.setDefaultValue(resultSet.getString("COLUMN_DEF"));
                    column.setOrdinalPosition(resultSet.getInt("ORDINAL_POSITION"));

                    // Additional properties
                    column.setDecimalDigits(resultSet.getInt("DECIMAL_DIGITS"));
                    column.setRemarks(resultSet.getString("REMARKS"));

                    columns.add(column);
                }
            }

            // Sort by ordinal position
            columns.sort(Comparator.comparing(DatabaseColumn::getOrdinalPosition));

        } catch (SQLException e) {
            log.error("Error getting columns for table '{}' from DataSource", tableName, e);
            throw new DatabaseConnectionException("Failed to retrieve columns for table " + tableName + ": " + e.getMessage(), e);
        } finally {
            // Close the temporary DataSource if it's HikariDataSource
            if (dataSource instanceof HikariDataSource) {
                ((HikariDataSource) dataSource).close();
            }
        }

        return columns;
    }

    /**
     * Get table row count (expensive operation, use carefully)
     */
    private Long getTableRowCount(Connection connection, String tableName) {
        try (PreparedStatement stmt = connection.prepareStatement("SELECT COUNT(*) FROM " + tableName);
             ResultSet rs = stmt.executeQuery()) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        } catch (SQLException e) {
            log.warn("Could not get row count for table '{}': {}", tableName, e.getMessage());
            // Don't throw exception, just return null
        }
        return null;
    }
}