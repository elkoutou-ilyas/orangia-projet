package com.orangia.exception;

/**
 * Exception thrown when an authentication attempt fails.
 *
 * <p>Use this exception in the Security/Service layer when a user provides
 * invalid credentials, an expired session is detected, or identity cannot
 * be verified (e.g. wrong password, unknown username).</p>
 */
public class AuthenticationException extends RuntimeException {

    public AuthenticationException(String message) {
        super(message);
    }

    public AuthenticationException(String message, Throwable cause) {
        super(message, cause);
    }

    public AuthenticationException(Throwable cause) {
        super(cause);
    }
}
