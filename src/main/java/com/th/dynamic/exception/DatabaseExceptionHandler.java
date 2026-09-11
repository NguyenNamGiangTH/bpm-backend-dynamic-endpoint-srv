package com.th.dynamic.exception;

import com.th.dynamic.dto.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;

/**
 * Exception handler for database-related operations
 */
@RestControllerAdvice
@Slf4j
public class DatabaseExceptionHandler {

    @ExceptionHandler(SQLException.class)
    public ResponseEntity<ApiResponse<Void>> handleSQLException(SQLException ex) {
        log.error("SQL Exception occurred: {}", ex.getMessage(), ex);

        String message = "Database error: " + ex.getMessage();
        if (ex.getSQLState() != null) {
            message += " (SQL State: " + ex.getSQLState() + ")";
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error(message));
    }

    @ExceptionHandler(SQLTimeoutException.class)
    public ResponseEntity<ApiResponse<Void>> handleSQLTimeoutException(SQLTimeoutException ex) {
        log.error("SQL Timeout Exception occurred: {}", ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.REQUEST_TIMEOUT)
                .body(ApiResponse.error("Query execution timed out: " + ex.getMessage()));
    }

    @ExceptionHandler(DatabaseConnectionException.class)
    public ResponseEntity<ApiResponse<Void>> handleDatabaseConnectionException(DatabaseConnectionException ex) {
        log.error("Database Connection Exception occurred: {}", ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error("Database connection error: " + ex.getMessage()));
    }

    @ExceptionHandler(QueryValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleQueryValidationException(QueryValidationException ex) {
        log.error("Query Validation Exception occurred: {}", ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiResponse.error("Query validation error: " + ex.getMessage()));
    }

    @ExceptionHandler(SchemaInspectionException.class)
    public ResponseEntity<ApiResponse<Void>> handleSchemaInspectionException(SchemaInspectionException ex) {
        log.error("Schema Inspection Exception occurred: {}", ex.getMessage(), ex);

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("Schema inspection error: " + ex.getMessage()));
    }
}