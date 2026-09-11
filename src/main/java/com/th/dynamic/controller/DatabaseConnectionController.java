package com.th.dynamic.controller;

import com.th.dynamic.dto.*;
import com.th.dynamic.exception.DatabaseConnectionException;
import com.th.dynamic.service.DatabaseConnectionService;
import com.th.dynamic.service.DatabaseSchemaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/database-connections")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Database Connections", description = "APIs for managing database connections and schema inspection")
public class DatabaseConnectionController {

    private final DatabaseConnectionService connectionService;
    private final DatabaseSchemaService databaseSchemaService;

    @Operation(summary = "Create new database connection", description = "Create a new database connection configuration")
    @PostMapping
    public ResponseEntity<ApiResponse<DatabaseConnectionDto>> createConnection(
            @Valid @RequestBody CreateDatabaseConnectionRequest request) {

        log.info("Creating database connection: {}", request.getConnectionName());
        DatabaseConnectionDto connection = connectionService.createConnection(request);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(connection, "Database connection created successfully"));
    }

    @Operation(summary = "Get all database connections with pagination and filters",
            description = "Retrieve database connections with pagination and optional filtering")
    @GetMapping
    public ResponseEntity<ApiResponse<Page<DatabaseConnectionDto>>> getAllConnections(
            @Parameter(description = "Page number (0-based)")
            @RequestParam(value = "page", defaultValue = "0") int page,

            @Parameter(description = "Page size")
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize,

            @Parameter(description = "Search by connection name")
            @RequestParam(value = "connectionName", required = false) String connectionName,

            @Parameter(description = "Filter by status (ACTIVE/INACTIVE)")
            @RequestParam(value = "status", required = false) String status,

            @Parameter(description = "Filter by database type")
            @RequestParam(value = "databaseType", required = false) String databaseType,

            @Parameter(description = "Sort field")
            @RequestParam(value = "sortField", defaultValue = "createdAt") String sortField,

            @Parameter(description = "Sort direction (asc/desc)")
            @RequestParam(value = "sortDirection", defaultValue = "desc") String sortDirection) {

        log.debug("Getting database connections with filters - page: {}, size: {}, connectionName: {}, status: {}, databaseType: {}",
                page, pageSize, connectionName, status, databaseType);

        // Create sort object
        Sort sort = Sort.by(
                sortDirection.equalsIgnoreCase("desc") ? Sort.Direction.DESC : Sort.Direction.ASC,
                sortField
        );

        // Create pageable
        Pageable pageable = PageRequest.of(page, pageSize, sort);

        // Get filtered results
        Page<DatabaseConnectionDto> result = connectionService.getAllConnectionsWithFilters(
                pageable, connectionName, status, databaseType);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @Operation(summary = "Get database connection by ID", description = "Retrieve a specific database connection")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DatabaseConnectionDto>> getConnectionById(
            @Parameter(description = "Connection ID") @PathVariable UUID id) {

        DatabaseConnectionDto connection = connectionService.getConnectionById(id);
        return ResponseEntity.ok(ApiResponse.success(connection));
    }

    @Operation(summary = "Update database connection", description = "Update an existing database connection")
    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<DatabaseConnectionDto>> updateConnection(
            @Parameter(description = "Database connection ID") @PathVariable UUID id,
            @Valid @RequestBody UpdateDatabaseConnectionRequest request) {

        log.info("Updating database connection: {}", id);
        DatabaseConnectionDto connection = connectionService.updateConnection(id, request);

        return ResponseEntity.ok(ApiResponse.success(connection, "Database connection updated successfully"));
    }

    @Operation(summary = "Delete database connection", description = "Delete a database connection")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> deleteConnection(
            @Parameter(description = "Connection ID") @PathVariable UUID id) {

        log.info("Deleting database connection: {}", id);
        connectionService.deleteConnection(id);

        return ResponseEntity.ok(ApiResponse.success(null, "Database connection deleted successfully"));
    }

    @Operation(summary = "Test database connection", description = "Test connectivity to the database")
    @PostMapping("/{id}/test")
    public ResponseEntity<ApiResponse<TestConnectionResponse>> testConnection(
            @Parameter(description = "Connection ID") @PathVariable UUID id) {

        log.info("Testing database connection: {}", id);
        TestConnectionResponse response = connectionService.testConnection(id);

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @Operation(summary = "Get active connections", description = "Retrieve all active database connections")
    @GetMapping("/active")
    public ResponseEntity<ApiResponse<List<DatabaseConnectionDto>>> getActiveConnections() {

        List<DatabaseConnectionDto> connections = connectionService.getActiveConnections();
        return ResponseEntity.ok(ApiResponse.success(connections));
    }

    @Operation(summary = "Get connection by name", description = "Retrieve database connection by name")
    @GetMapping("/by-name/{connectionName}")
    public ResponseEntity<ApiResponse<DatabaseConnectionDto>> getConnectionByName(
            @Parameter(description = "Connection name") @PathVariable String connectionName) {

        DatabaseConnectionDto connection = connectionService.getConnectionByName(connectionName);
        if (connection == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(ApiResponse.success(connection));
    }

    // NEW ENDPOINTS FOR DATABASE SCHEMA INSPECTION

    @Operation(
            summary = "Get database tables",
            description = "Retrieve all tables and views from the specified database connection"
    )
    @GetMapping("/{id}/tables")
    public ResponseEntity<ApiResponse<List<DatabaseTable>>> getDatabaseTables(
            @Parameter(description = "Database connection ID") @PathVariable UUID id) {

        log.info("Getting tables for database connection: {}", id);
        List<DatabaseTable> tables = databaseSchemaService.getTables(id);

        return ResponseEntity.ok(ApiResponse.success(tables,
                String.format("Retrieved %d tables successfully", tables.size())));
    }

    @Operation(
            summary = "Get table columns",
            description = "Retrieve all columns and metadata for a specific table"
    )
    @GetMapping("/{id}/tables/{tableName}/columns")
    public ResponseEntity<ApiResponse<List<DatabaseColumn>>> getTableColumns(
            @Parameter(description = "Database connection ID") @PathVariable UUID id,
            @Parameter(description = "Table name") @PathVariable String tableName) {

        log.info("Getting columns for table '{}' in connection: {}", tableName, id);
        List<DatabaseColumn> columns = databaseSchemaService.getColumns(id, tableName);

        return ResponseEntity.ok(ApiResponse.success(columns,
                String.format("Retrieved %d columns for table '%s'", columns.size(), tableName)));
    }

    @Operation(
            summary = "Test SQL query",
            description = "Execute and test a SQL query against the specified database connection"
    )
    @PostMapping("/{id}/test-query")
    public ResponseEntity<ApiResponse<QueryTestResult>> testQuery(
            @Parameter(description = "Database connection ID") @PathVariable UUID id,
            @Valid @RequestBody QueryTestRequest request) {

        log.info("Testing query for connection: {} with query type: {}", id,
                request.getValidateOnly() ? "validation" : "execution");

        QueryTestResult result = databaseSchemaService.testQuery(id, request);

        String message = result.getSuccess() ?
                "Query executed successfully" :
                "Query execution failed: " + result.getErrorMessage();

        return ResponseEntity.ok(ApiResponse.success(result, message));
    }

    @Operation(summary = "Search database connections",
            description = "Search database connections with pagination (alternative endpoint)")
    @GetMapping("/search")
    public ResponseEntity<ApiResponse<Page<DatabaseConnectionDto>>> searchConnections(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "databaseType", required = false) String databaseType) {

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<DatabaseConnectionDto> result = connectionService.getAllConnectionsWithFilters(
                pageable, search, status, databaseType);

        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @Operation(summary = "Get all database connections (simple list)",
            description = "Retrieve all database connections as simple list (for dropdowns)")
    @GetMapping("/all")
    public ResponseEntity<ApiResponse<List<DatabaseConnectionDto>>> getAllConnectionsSimple() {
        List<DatabaseConnectionDto> connections = connectionService.getAllConnections();
        return ResponseEntity.ok(ApiResponse.success(connections));
    }

    @Operation(
            summary = "Test database connection without saving",
            description = "Test connectivity to database using provided configuration without saving to database"
    )
    @PostMapping("/test-connection")
    public ResponseEntity<ApiResponse<TestConnectionResponse>> testConnectionWithoutSave(
            @Valid @RequestBody TestConnectionRequest request) {

        log.info("Testing database connection without saving: {}", request.getConnectionName());

        try {
            TestConnectionResponse response = connectionService.testConnectionWithoutSave(request);
            return ResponseEntity.ok(ApiResponse.success(response));
        } catch (Exception e) {
            log.error("Failed to test connection: {}", e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.success(
                    TestConnectionResponse.builder()
                            .success(false)
                            .message("Connection test failed: " + e.getMessage())
                            .responseTimeMs(0L)
                            .testedAt(LocalDateTime.now())
                            .build()
            ));
        }
    }

    /**
     * Get database tables without saving connection
     */
    @Operation(
            summary = "Get database tables without save",
            description = "Retrieve all tables from database using connection data without saving the connection"
    )
    @PostMapping("/tables-without-save")
    public ResponseEntity<ApiResponse<List<DatabaseTable>>> getTablesWithoutSave(
            @Valid @RequestBody TestConnectionRequest request) {

        log.info("Getting tables for database connection without save: {}", request.getConnectionName());

        try {
            // Test connection first
            TestConnectionResponse testResult = connectionService.testConnectionWithoutSave(request);
            if (!testResult.getSuccess()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Connection test failed: " + testResult.getMessage()));
            }

            // Get tables using temporary connection
            List<DatabaseTable> tables = databaseSchemaService.getTablesWithoutSave(request);

            return ResponseEntity.ok(ApiResponse.success(tables,
                    String.format("Retrieved %d tables successfully", tables.size())));

        } catch (DatabaseConnectionException e) {
            log.error("Database connection error while getting tables without save", e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Database connection failed: " + e.getMessage()));
        } catch (Exception e) {
            log.error("Error getting tables without save", e);
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get tables: " + e.getMessage()));
        }
    }

    /**
     * Get table columns without saving connection
     */
    @Operation(
            summary = "Get table columns without save",
            description = "Retrieve all columns for a specific table using connection data without saving the connection"
    )
    @PostMapping("/table-columns-without-save")
    public ResponseEntity<ApiResponse<List<DatabaseColumn>>> getTableColumnsWithoutSave(
            @Valid @RequestBody TableColumnsWithoutSaveRequest request) {

        log.info("Getting columns for table '{}' without save connection: {}",
                request.getTableName(), request.getConnectionName());

        try {
            // Test connection first
            TestConnectionResponse testResult = connectionService.testConnectionWithoutSave(request);
            if (!testResult.getSuccess()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Connection test failed: " + testResult.getMessage()));
            }

            // Get columns using temporary connection
            List<DatabaseColumn> columns = databaseSchemaService.getTableColumnsWithoutSave(
                    request, request.getTableName());

            return ResponseEntity.ok(ApiResponse.success(columns,
                    String.format("Retrieved %d columns for table '%s'", columns.size(), request.getTableName())));

        } catch (DatabaseConnectionException e) {
            log.error("Database connection error while getting columns without save", e);
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Database connection failed: " + e.getMessage()));
        } catch (Exception e) {
            log.error("Error getting columns without save", e);
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get columns: " + e.getMessage()));
        }
    }
}