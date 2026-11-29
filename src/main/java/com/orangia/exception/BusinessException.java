package com.orangia.exception;

/**
 * Exception thrown when a business rule or domain constraint is violated.
 *
 * <p>Use this exception in the Service layer when an operation is technically
 * valid but violates an application business rule (e.g. duplicate entry,
 * invalid state transition, insufficient stock).</p>
 */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }

    public BusinessException(String message, Throwable cause) {
        super(message, cause);
    }

    public BusinessException(Throwable cause) {
        super(cause);
    }
}
