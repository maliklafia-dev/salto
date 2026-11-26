package com.amundi.foa.pretrade.application;

/**
 * Request rejected at the application boundary. The message is safe to return to the caller.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
