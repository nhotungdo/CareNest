package com.carenest.backend.exception;

public class BadRequestException extends RuntimeException {
    public BadRequestException() {
        super("Invalid request");
    }
}
