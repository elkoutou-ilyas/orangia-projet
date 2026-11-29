package com.orangia.exception;

/**
 * Exception thrown when an authenticated user attempts an action
 * they are not authorized to perform.
 *
 * <p>Use this exception in the Security/Service layer when a user's role
 * does not grant access to a requested resource or operation
 * (e.g. an RH user trying to access Admin functions).</p>
 */
public class AuthorizationException extends RuntimeException {

    public AuthorizationException(String message) {
        super(message);
    }

    public AuthorizationException(String message, Throwable cause) {
        super(message, cause);
    }

    public AuthorizationException(Throwable cause) {
        super(cause);
    }
}
