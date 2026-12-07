package com.carenest.backend.exception;

public class NotImplementedException extends RuntimeException {
    public NotImplementedException() {
        super("This operation is not implemented");
    }
}
