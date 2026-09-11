package com.th.dynamic.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.th.dynamic.entity.DynamicEndpoint;
import com.th.dynamic.processor.ScriptableProcessor;
import com.zaxxer.hikari.HikariDataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.camel.Exchange;
import org.apache.camel.Processor;
import org.apache.camel.converter.stream.InputStreamCache;
import org.apache.commons.io.IOUtils;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
@Slf4j
public class DynamicProcessor implements Processor {

    private final DynamicDatabaseSelector databaseSelector;
    private final DatabaseConnectionService connectionService;
    private final ObjectMapper objectMapper;
    private final ScriptableProcessor scriptableProcessor;

    @Override
    public void process(Exchange exchange) throws Exception {

        DynamicEndpoint endpoint = getEndpointFromExchange(exchange);

        if (endpoint == null) {
            throw new IllegalStateException("Endpoint information not found in exchange");
        }
        log.debug("Processing endpoint: {} (ID: {})", endpoint.getEndpointName(), endpoint.getId());

        try{
            // STEP 1: Execute PreProcessor nếu có
            if (endpoint.getPreProcessor() != null && !endpoint.getPreProcessor().trim().isEmpty()) {
                log.debug("Executing preProcessor for endpoint: {}", endpoint.getEndpointName());
                scriptableProcessor.executePreProcessor(endpoint.getPreProcessor(), exchange);
            }

            // STEP 2: Thực hiện logic xử lý SQL như cũ
            executeMainLogic(endpoint, exchange);

            // STEP 3: Execute PostProcessor nếu có
            if (endpoint.getPostProcessor() != null && !endpoint.getPostProcessor().trim().isEmpty()) {
                log.debug("Executing postProcessor for endpoint: {}", endpoint.getEndpointName());
                scriptableProcessor.executePostProcessor(endpoint.getPostProcessor(), exchange);
            }

            log.info("Endpoint processing completed successfully: {}", endpoint.getEndpointName());

        } catch (Exception e) {
            log.error("Error processing endpoint {}: {}", endpoint.getEndpointName(), e.getMessage());

            // STEP 4: Execute Error Handler nếu có
            if (endpoint.getErrorHandler() != null && !endpoint.getErrorHandler().trim().isEmpty()) {
                try {
                    log.debug("Executing error handler for endpoint: {}", endpoint.getEndpointName());
                    // Set exception trong exchange để error handler có thể access
                    exchange.setProperty("CamelExceptionCaught", e);
                    scriptableProcessor.executePostProcessor(endpoint.getErrorHandler(), exchange);
                    return; // Error handler đã xử lý response
                } catch (Exception errorHandlerException) {
                    log.error("Error handler execution failed: {}", errorHandlerException.getMessage());
                }
            }

            // Fallback error response nếu không có error handler hoặc error handler fail
            createDefaultErrorResponse(exchange, e, endpoint.getEndpointName());
        }
    }

    /**
     * Thực hiện logic chính: database selection và SQL execution
     */
    private void executeMainLogic(DynamicEndpoint endpoint, Exchange exchange) throws Exception {
        String sqlQuery = endpoint.getSqlQuery();

        if (sqlQuery == null || sqlQuery.trim().isEmpty()) {
            log.debug("No SQL query defined for endpoint: {}", endpoint.getEndpointName());
            exchange.getIn().setBody(Collections.emptyList());
            return;
        }

        // Select database connection
        UUID connectionId = databaseSelector.selectDatabase(endpoint, exchange);
        log.debug("Selected database connection: {} for endpoint: {}", connectionId, endpoint.getEndpointName());

        // Set header for tracking
        exchange.getIn().setHeader("X-Database-Used", connectionId.toString());

        // 🔥 CRITICAL FIX: Check for processedParams from PreProcessor
        Map<String, Object> parameters;
        Object processedParams = exchange.getProperty("processedParams");

        if (processedParams != null && processedParams instanceof Map) {
            // Use processedParams if available (set by PreProcessor)
            log.debug("Using processedParams from PreProcessor: {}", processedParams);
            parameters = (Map<String, Object>) processedParams;
        } else {
            // Fallback to extracting from request
            log.debug("No processedParams found, extracting from request");
            parameters = extractParameters(exchange);
        }

        log.debug("Final parameters for SQL execution: {}", parameters);

        // Process SQL query
        String processedSql = processSqlQuery(sqlQuery, parameters);
        log.debug("Processed SQL: {}", processedSql);

        // Execute query
        DataSource dataSource = connectionService.getDataSource(connectionId);
        Object result = executeSqlQuery(dataSource, processedSql, parameters, endpoint);

        // Set response
        exchange.getIn().setBody(result);
        exchange.getIn().setHeader("Content-Type", "application/json");

        log.debug("Database query executed successfully. Returned {} records for endpoint: {}",
                result instanceof List ? ((List<?>) result).size() : "N/A",
                endpoint.getEndpointName());
    }

    private String processSqlQuery(String sqlQuery, Map<String, Object> parameters) {
        return sqlQuery;
    }

    private Object executeSqlQuery(DataSource dataSource, String sqlQuery, Map<String, Object> parameters, DynamicEndpoint endpoint) throws SQLException {
        // Convert named parameters to positional parameters
        List<Object> paramValues = new ArrayList<>();
        String processedQuery = convertNamedToPositionalParams(sqlQuery, parameters, paramValues);

        log.debug("Processed SQL query: {}", processedQuery);
        log.debug("Parameter values: {}", paramValues);

        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(processedQuery)) {

            // Set parameters
            for (int i = 0; i < paramValues.size(); i++) {
                Object value = paramValues.get(i);
                log.debug("Set parameter {} = {} (type: {})",
                        i + 1, value, value != null ? value.getClass().getSimpleName() : "null");
                statement.setObject(i + 1, value);
            }
            log.debug("Set {} parameters successfully", paramValues.size());

            // Determine query type
            String upperQuery = processedQuery.trim().toUpperCase();

            if (upperQuery.startsWith("SELECT")) {
                // Execute SELECT query
                try (ResultSet resultSet = statement.executeQuery()) {
                    List<Map<String, Object>> results = new ArrayList<>();
                    ResultSetMetaData metaData = resultSet.getMetaData();
                    int columnCount = metaData.getColumnCount();

                    log.debug("ResultSet metadata - Column count: {}", columnCount);
                    List<String> columnNames = new ArrayList<>();
                    for (int i = 1; i <= columnCount; i++) {
                        columnNames.add(metaData.getColumnLabel(i));
                    }
                    log.debug("Columns: {}", String.join(", ", columnNames));

                    while (resultSet.next()) {
                        Map<String, Object> row = new HashMap<>();
                        for (int i = 1; i <= columnCount; i++) {
                            String columnName = metaData.getColumnLabel(i);
                            Object value = resultSet.getObject(i);
                            row.put(columnName, value);
                        }
                        results.add(row);
                    }
                    log.debug("SELECT query processed {} rows successfully", results.size());
                    return results;
                }
            } else if (upperQuery.startsWith("INSERT") || upperQuery.startsWith("UPDATE") || upperQuery.startsWith("DELETE")) {
                // Execute DML query
                int affectedRows = statement.executeUpdate();
                Map<String, Object> result = new HashMap<>();
                result.put("affectedRows", affectedRows);
                result.put("success", true);
                log.debug("DML query executed, affected rows: {}", affectedRows);
                return result;
            } else {
                // Execute other types of queries
                boolean hasResultSet = statement.execute();
                if (hasResultSet) {
                    try (ResultSet resultSet = statement.getResultSet()) {
                        List<Map<String, Object>> results = new ArrayList<>();
                        ResultSetMetaData metaData = resultSet.getMetaData();
                        int columnCount = metaData.getColumnCount();

                        while (resultSet.next()) {
                            Map<String, Object> row = new HashMap<>();
                            for (int i = 1; i <= columnCount; i++) {
                                String columnName = metaData.getColumnLabel(i);
                                Object value = resultSet.getObject(i);
                                row.put(columnName, value);
                            }
                            results.add(row);
                        }
                        return results;
                    }
                } else {
                    int updateCount = statement.getUpdateCount();
                    Map<String, Object> result = new HashMap<>();
                    result.put("updateCount", updateCount);
                    result.put("success", true);
                    return result;
                }
            }
        }
    }

    private String convertNamedToPositionalParams(String sqlQuery, Map<String, Object> parameters, List<Object> paramValues) {
        log.debug("Original SQL query: {}", sqlQuery);

        // Pattern to match :paramName
        Pattern pattern = Pattern.compile(":(\\w+)");
        Matcher matcher = pattern.matcher(sqlQuery);

        StringBuffer result = new StringBuffer();

        while (matcher.find()) {
            String paramName = matcher.group(1);
            Object value = parameters.get(paramName);

            if (value != null) {
                log.debug("Found parameter: {} = {}", paramName, value);
                matcher.appendReplacement(result, "?");
                paramValues.add(value);
            } else {
                log.warn("Parameter {} not found in parameters map", paramName);
                matcher.appendReplacement(result, "?");
                paramValues.add(null);
            }
        }
        matcher.appendTail(result);

        String processedQuery = result.toString();
        log.debug("Converting named to positional - Original: {}, Processed: {}", sqlQuery, processedQuery);
        log.debug("Extracted {} parameter values", paramValues.size());

        return processedQuery;
    }

    /**
     * Tạo default error response
     */
    private void createDefaultErrorResponse(Exchange exchange, Exception e, String endpointName) {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put("success", false);
        errorResponse.put("error", e.getMessage());
        errorResponse.put("endpoint", endpointName);
        errorResponse.put("timestamp", java.time.Instant.now().toString());

        exchange.getIn().setBody(errorResponse);
        exchange.getIn().setHeader("Content-Type", "application/json");
        exchange.getIn().setHeader(Exchange.HTTP_RESPONSE_CODE, 500);
    }

    /**
     * Helper method để lấy endpoint từ cả property và header
     */
    private DynamicEndpoint getEndpointFromExchange(Exchange exchange) {
        // Thử lấy từ property trước (normal request)
        DynamicEndpoint endpoint = exchange.getProperty("endpoint", DynamicEndpoint.class);

        if (endpoint != null) {
            log.debug("Found endpoint in exchange property");
            return endpoint;
        }

        // Nếu không có trong property, thử lấy từ header (test request)
        endpoint = exchange.getIn().getHeader("endpoint", DynamicEndpoint.class);

        if (endpoint != null) {
            log.debug("Found endpoint in exchange header (test mode)");
            return endpoint;
        }

        // Thử lấy từ endpointId nếu có
        String endpointId = exchange.getProperty("endpointId", String.class);
        if (endpointId == null) {
            endpointId = exchange.getIn().getHeader("endpointId", String.class);
        }

        if (endpointId != null) {
            log.debug("Found endpointId: {}, attempting to load endpoint", endpointId);
        }

        log.warn("Endpoint not found in exchange property, header, or endpointId");
        return null;
    }

    /**
     * Extract parameters từ HTTP request
     */
    private Map<String, Object> extractParameters(Exchange exchange) {
        Map<String, Object> params = new HashMap<>();

        try {
            // 1. Extract query parameters từ query string
            String queryString = exchange.getIn().getHeader("CamelHttpQuery", String.class);
            if (queryString != null && !queryString.trim().isEmpty()) {
                Map<String, String> queryParams = parseQueryString(queryString);
                params.putAll(queryParams);
            }

            // 2. Extract query parameters từ individual headers (Camel cũng tách ra thành các headers riêng)
            Map<String, Object> headers = exchange.getIn().getHeaders();
            if (headers != null) {
                headers.entrySet().stream()
                        .filter(entry -> entry.getKey().startsWith("CamelHttpQuery."))
                        .forEach(entry -> {
                            String paramName = entry.getKey().substring("CamelHttpQuery.".length());
                            params.put(paramName, entry.getValue());
                        });
            }

            // 3. Extract path parameters
            Map<String, Object> pathParams = exchange.getIn().getHeader("CamelHttpPath", Map.class);
            if (pathParams != null) {
                params.putAll(pathParams);
            }

            // 4. Extract individual URI template parameters (nếu có)
            headers.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("CamelHttpUri."))
                    .forEach(entry -> {
                        String paramName = entry.getKey().substring("CamelHttpUri.".length());
                        params.put(paramName, entry.getValue());
                    });

            // 5. Extract custom headers
            headers.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith("X-") || entry.getKey().startsWith("Custom-"))
                    .forEach(entry -> params.put(entry.getKey(), entry.getValue()));

            // 6. FIXED: Extract and parse JSON body for POST/PUT requests
            Object body = exchange.getIn().getBody();
            if (body != null) {
                try {
                    if (body instanceof Map) {
                        // Already a Map
                        params.putAll((Map<String, Object>) body);
                    } else if (body instanceof String) {
                        // Parse JSON string
                        Map<String, Object> bodyMap = objectMapper.readValue((String) body,
                                new TypeReference<Map<String, Object>>() {});
                        params.putAll(bodyMap);
                    } else if (body instanceof InputStream || body instanceof InputStreamCache) {
                        // Parse InputStream/InputStreamCache (most common case)
                        String bodyString;
                        if (body instanceof InputStreamCache) {
                            bodyString = exchange.getIn().getBody(String.class);
                        } else {
                            bodyString = IOUtils.toString((InputStream) body, StandardCharsets.UTF_8);
                        }

                        if (bodyString != null && !bodyString.trim().isEmpty()) {
                            Map<String, Object> bodyMap = objectMapper.readValue(bodyString,
                                    new TypeReference<Map<String, Object>>() {});
                            params.putAll(bodyMap);
                        }
                    } else {
                        // Try to convert other types to String and parse
                        String bodyString = body.toString();
                        if (bodyString != null && !bodyString.trim().isEmpty() &&
                                (bodyString.startsWith("{") || bodyString.startsWith("["))) {
                            Map<String, Object> bodyMap = objectMapper.readValue(bodyString,
                                    new TypeReference<Map<String, Object>>() {});
                            params.putAll(bodyMap);
                        }
                    }
                } catch (Exception e) {
                    log.warn("Failed to parse request body as JSON: {}", e.getMessage());
                    log.debug("Body type: {}, Body content: {}", body.getClass().getSimpleName(), body);
                }
            }

            // 7. Log để debug
            log.debug("Query string: {}", queryString);
            log.debug("All headers: {}", headers.keySet());
            log.debug("Body type: {}", body != null ? body.getClass().getSimpleName() : "null");
            log.debug("Extracted parameters: {}", params);

        } catch (Exception e) {
            log.warn("Error extracting parameters: {}", e.getMessage(), e);
        }

        return params;
    }

    /**
     * Parse query string thành key-value pairs
     */
    private Map<String, String> parseQueryString(String queryString) {
        Map<String, String> params = new HashMap<>();

        if (queryString == null || queryString.trim().isEmpty()) {
            return params;
        }

        try {
            String[] pairs = queryString.split("&");
            for (String pair : pairs) {
                String[] keyValue = pair.split("=", 2);
                if (keyValue.length == 2) {
                    String key = java.net.URLDecoder.decode(keyValue[0], "UTF-8");
                    String value = java.net.URLDecoder.decode(keyValue[1], "UTF-8");
                    params.put(key, value);
                } else if (keyValue.length == 1) {
                    params.put(keyValue[0], "");
                }
            }
        } catch (Exception e) {
            log.warn("Failed to parse query string: {}", queryString, e);
        }

        return params;
    }

    /**
     * Process SQL query với parameters
     */
    private String processSQLQuery(String sqlQuery, Map<String, Object> params) {
        if (sqlQuery == null || sqlQuery.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL query cannot be null or empty");
        }

        String processedSQL = sqlQuery;

        try {
            // Replace placeholders với actual values
            // Pattern: ${paramName} hoặc #{paramName}
            Pattern pattern = Pattern.compile("\\$\\{([^}]+)\\}|#\\{([^}]+)\\}");
            Matcher matcher = pattern.matcher(sqlQuery);

            StringBuffer sb = new StringBuffer();
            while (matcher.find()) {
                String paramName = matcher.group(1) != null ?
                        matcher.group(1) : matcher.group(2);
                Object paramValue = params.get(paramName);

                if (paramValue != null) {
                    // Convert to string and escape SQL injection
                    String value = escapeSqlValue(paramValue.toString());
                    matcher.appendReplacement(sb, value);
                } else {
                    // Keep placeholder if parameter not found
                    matcher.appendReplacement(sb, "?");
                }
            }
            matcher.appendTail(sb);
            processedSQL = sb.toString();

        } catch (Exception e) {
            log.error("Error processing SQL query: {}", e.getMessage());
            throw new RuntimeException("Failed to process SQL query", e);
        }

        log.debug("Processed SQL: {}", processedSQL);
        return processedSQL;
    }

    /**
     * Execute SQL query - SỬA: Fix log syntax và improve error handling
     */
    private List<Map<String, Object>> executeQuery(HikariDataSource dataSource,
                                                   String processedSQL,
                                                   Map<String, Object> params) {
        List<Map<String, Object>> results = new ArrayList<>();

        try (Connection connection = dataSource.getConnection()) {

            // Determine if it's a SELECT query or modification query
            String trimmedSQL = processedSQL.trim().toUpperCase();

            if (trimmedSQL.startsWith("SELECT") || trimmedSQL.startsWith("WITH")) {
                // Execute SELECT query
                results = executeSelectQuery(connection, processedSQL, params);

            } else if (trimmedSQL.startsWith("INSERT") ||
                    trimmedSQL.startsWith("UPDATE") ||
                    trimmedSQL.startsWith("DELETE")) {
                // Execute modification query (handles RETURNING automatically)
                results = executeModificationQuery(connection, processedSQL, params);

            } else {
                throw new IllegalArgumentException("Unsupported SQL operation: " +
                        trimmedSQL.substring(0, Math.min(20, trimmedSQL.length())));
            }

        } catch (Exception e) {
            log.error("Error executing query: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to execute database query", e);
        }

        log.debug("Query execution results: {}", results);
        log.info("Query executed successfully, returned {} records", results.size());

        return results;
    }

    /**
     * Execute SELECT query - CẢI THIỆN: Better error handling và logging
     */
//    private List<Map<String, Object>> executeSelectQuery(Connection connection,
//                                                         String sql,
//                                                         Map<String, Object> params) throws Exception {
//        List<Map<String, Object>> results = new ArrayList<>();
//
//        log.debug("Executing SELECT query: {}", sql);
//
//        try (PreparedStatement statement = connection.prepareStatement(sql)) {
//
//            // Set parameters if any
//            setStatementParameters(statement, sql, params);
//
//            try (ResultSet resultSet = statement.executeQuery()) {
//                ResultSetMetaData metaData = resultSet.getMetaData();
//                int columnCount = metaData.getColumnCount();
//
//                log.debug("ResultSet metadata - Column count: {}", columnCount);
//
//                // Log column names for debugging
//                if (log.isDebugEnabled()) {
//                    StringBuilder columnNames = new StringBuilder("Columns: ");
//                    for (int i = 1; i <= columnCount; i++) {
//                        if (i > 1) columnNames.append(", ");
//                        columnNames.append(metaData.getColumnLabel(i));
//                    }
//                    log.debug(columnNames.toString());
//                }
//
//                int rowCount = 0;
//                while (resultSet.next()) {
//                    Map<String, Object> row = new LinkedHashMap<>();
//
//                    for (int i = 1; i <= columnCount; i++) {
//                        String columnName = metaData.getColumnLabel(i);
//                        Object value = resultSet.getObject(i);
//                        row.put(columnName, value);
//                    }
//
//                    results.add(row);
//                    rowCount++;
//
//                    // Log first few rows for debugging
//                    if (log.isDebugEnabled() && rowCount <= 3) {
//                        log.debug("Row {}: {}", rowCount, row);
//                    }
//                }
//
//                log.debug("SELECT query processed {} rows successfully", rowCount);
//            }
//        } catch (SQLException e) {
//            log.error("SQL execution error: {}", e.getMessage(), e);
//            throw new RuntimeException("Failed to execute SELECT query", e);
//        }
//
//        log.debug("SELECT query returned {} rows", results.size());
//        return results;
//    }

    /**
     * Execute INSERT/UPDATE/DELETE query
     */
    private List<Map<String, Object>> executeModificationQuery(Connection connection,
                                                               String sql,
                                                               Map<String, Object> params) throws Exception {
        List<Map<String, Object>> results = new ArrayList<>();

        try (PreparedStatement statement = connection.prepareStatement(sql)) {

            // Set parameters if any
            setStatementParameters(statement, sql, params);

            // Check if SQL has RETURNING clause
            String upperCaseSQL = sql.trim().toUpperCase();
            boolean hasReturning = upperCaseSQL.contains("RETURNING");

            if (hasReturning) {
                // Use executeQuery() for SQL with RETURNING clause
                log.debug("Executing modification query with RETURNING clause");

                try (ResultSet resultSet = statement.executeQuery()) {
                    ResultSetMetaData metaData = resultSet.getMetaData();
                    int columnCount = metaData.getColumnCount();

                    while (resultSet.next()) {
                        Map<String, Object> row = new LinkedHashMap<>();
                        for (int i = 1; i <= columnCount; i++) {
                            String columnName = metaData.getColumnName(i);
                            Object value = resultSet.getObject(i);
                            row.put(columnName, value);
                        }
                        results.add(row);
                    }
                }

                log.debug("Modification query with RETURNING returned {} rows", results.size());

            } else {
                // Use executeUpdate() for normal modification queries
                log.debug("Executing normal modification query");

                int affectedRows = statement.executeUpdate();

                // Return result with affected rows count
                Map<String, Object> result = new HashMap<>();
                result.put("affectedRows", affectedRows);
                result.put("success", true);
                result.put("message", "Query executed successfully");

                results.add(result);

                log.debug("Modification query affected {} rows", affectedRows);
            }
        }

        return results;
    }

    /**
     * Set parameters cho PreparedStatement
     */
    private void setStatementParameters(PreparedStatement statement,
                                        String sql,
                                        Map<String, Object> params) throws Exception {
        // Count số lượng ? trong SQL
        int paramCount = sql.length() - sql.replace("?", "").length();

        if (paramCount > 0) {
            log.debug("Setting {} parameters for prepared statement", paramCount);

            // Nếu có parameters, set chúng theo thứ tự
            int paramIndex = 1;
            for (Map.Entry<String, Object> param : params.entrySet()) {
                if (paramIndex > paramCount) break;

                Object value = param.getValue();
                if (value == null) {
                    statement.setNull(paramIndex, Types.NULL);
                } else if (value instanceof String) {
                    statement.setString(paramIndex, (String) value);
                } else if (value instanceof Integer) {
                    statement.setInt(paramIndex, (Integer) value);
                } else if (value instanceof Long) {
                    statement.setLong(paramIndex, (Long) value);
                } else if (value instanceof Double) {
                    statement.setDouble(paramIndex, (Double) value);
                } else if (value instanceof Boolean) {
                    statement.setBoolean(paramIndex, (Boolean) value);
                } else if (value instanceof Date) {
                    statement.setTimestamp(paramIndex, new Timestamp(((Date) value).getTime()));
                } else {
                    statement.setString(paramIndex, value.toString());
                }

                log.debug("Set parameter {}: {} = {}", paramIndex, param.getKey(), value);
                paramIndex++;
            }
        }
    }

    /**
     * Escape SQL value để tránh SQL injection
     */
    private String escapeSqlValue(String value) {
        if (value == null) {
            return "NULL";
        }

        // Basic escaping - trong production nên dùng PreparedStatement
        return "'" + value.replace("'", "''") + "'";
    }

    private List<Map<String, Object>> executeSelectQuery(Connection connection,
                                                         String sql,
                                                         Map<String, Object> params) throws Exception {
        List<Map<String, Object>> results = new ArrayList<>();

        log.debug("Original SQL query: {}", sql);

        // Convert named parameters to positional parameters
        String processedSQL = convertNamedToPositional(sql);
        List<Object> paramValues = extractParameterValues(sql, params);

        log.debug("Processed SQL query: {}", processedSQL);
        log.debug("Parameter values: {}", paramValues);

        try (PreparedStatement statement = connection.prepareStatement(processedSQL)) {

            // Set parameters by position
            setPositionalParameters(statement, paramValues);

            try (ResultSet resultSet = statement.executeQuery()) {
                ResultSetMetaData metaData = resultSet.getMetaData();
                int columnCount = metaData.getColumnCount();

                log.debug("ResultSet metadata - Column count: {}", columnCount);

                // Log column names for debugging
                if (log.isDebugEnabled()) {
                    StringBuilder columnNames = new StringBuilder("Columns: ");
                    for (int i = 1; i <= columnCount; i++) {
                        if (i > 1) columnNames.append(", ");
                        columnNames.append(metaData.getColumnLabel(i));
                    }
                    log.debug(columnNames.toString());
                }

                int rowCount = 0;
                while (resultSet.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();

                    for (int i = 1; i <= columnCount; i++) {
                        String columnName = metaData.getColumnLabel(i);
                        Object value = resultSet.getObject(i);
                        row.put(columnName, value);
                    }

                    results.add(row);
                    rowCount++;

                    // Log first few rows for debugging
                    if (log.isDebugEnabled() && rowCount <= 3) {
                        log.debug("Row {}: {}", rowCount, row);
                    }
                }

                log.debug("SELECT query processed {} rows successfully", rowCount);
            }
        } catch (SQLException e) {
            log.error("SQL execution error: {}", e.getMessage(), e);
            throw new RuntimeException("Failed to execute SELECT query", e);
        }

        log.debug("SELECT query returned {} rows", results.size());
        return results;
    }

    /**
     * Convert named parameters (:paramName) to positional parameters (?)
     */
    private String convertNamedToPositional(String sql) {
        if (sql == null) {
            return null;
        }

        // Replace all named parameters with positional parameters
        String processedSQL = sql.replaceAll(":\\w+", "?");

        log.debug("Converting named to positional - Original: {}, Processed: {}", sql, processedSQL);
        return processedSQL;
    }

    /**
     * Extract parameter values in the order they appear in the SQL
     */
    private List<Object> extractParameterValues(String sql, Map<String, Object> params) {
        List<Object> values = new ArrayList<>();

        if (sql == null || params == null || params.isEmpty()) {
            return values;
        }

        // Find all named parameters in order
        Pattern pattern = Pattern.compile(":(\\w+)");
        Matcher matcher = pattern.matcher(sql);

        while (matcher.find()) {
            String paramName = matcher.group(1);
            Object paramValue = params.get(paramName);

            if (paramValue != null) {
                values.add(paramValue);
                log.debug("Found parameter: {} = {}", paramName, paramValue);
            } else {
                values.add(null);
                log.warn("Parameter '{}' not found in params map, using NULL", paramName);
            }
        }

        log.debug("Extracted {} parameter values", values.size());
        return values;
    }

    /**
     * Set positional parameters in PreparedStatement
     */
    private void setPositionalParameters(PreparedStatement statement, List<Object> paramValues) throws SQLException {
        if (paramValues == null || paramValues.isEmpty()) {
            log.debug("No parameters to set");
            return;
        }

        for (int i = 0; i < paramValues.size(); i++) {
            Object value = paramValues.get(i);
            int paramIndex = i + 1; // PreparedStatement index starts from 1

            if (value == null) {
                statement.setNull(paramIndex, java.sql.Types.NULL);
                log.debug("Set parameter {} = NULL", paramIndex);
            } else {
                // Handle different data types
                if (value instanceof String) {
                    statement.setString(paramIndex, (String) value);
                } else if (value instanceof Integer) {
                    statement.setInt(paramIndex, (Integer) value);
                } else if (value instanceof Long) {
                    statement.setLong(paramIndex, (Long) value);
                } else if (value instanceof Double) {
                    statement.setDouble(paramIndex, (Double) value);
                } else if (value instanceof Float) {
                    statement.setFloat(paramIndex, (Float) value);
                } else if (value instanceof Boolean) {
                    statement.setBoolean(paramIndex, (Boolean) value);
                } else if (value instanceof java.util.Date) {
                    statement.setTimestamp(paramIndex, new java.sql.Timestamp(((java.util.Date) value).getTime()));
                } else if (value instanceof java.sql.Date) {
                    statement.setDate(paramIndex, (java.sql.Date) value);
                } else if (value instanceof java.sql.Timestamp) {
                    statement.setTimestamp(paramIndex, (java.sql.Timestamp) value);
                } else {
                    // Fallback to setObject for other types
                    statement.setObject(paramIndex, value);
                }

                log.debug("Set parameter {} = {} (type: {})", paramIndex, value, value.getClass().getSimpleName());
            }
        }

        log.debug("Set {} parameters successfully", paramValues.size());
    }
}