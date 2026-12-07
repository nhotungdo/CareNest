package com.carenest.backend.exception;

public class ConflictException extends RuntimeException {
    public ConflictException() {
        super("Request conflicts with existing data");
    }

    public ConflictException(String message) {
        super(message);
    }
}
