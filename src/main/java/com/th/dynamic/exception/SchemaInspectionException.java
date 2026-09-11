package com.th.dynamic.exception;

/**
 * Exception thrown when schema inspection operations fail
 */
public class SchemaInspectionException extends RuntimeException {

    public SchemaInspectionException(String message) {
        super(message);
    }

    public SchemaInspectionException(String message, Throwable cause) {
        super(message, cause);
    }
}