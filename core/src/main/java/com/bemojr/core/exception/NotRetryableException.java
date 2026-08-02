package com.bemojr.core.exception;

public class NotRetryableException extends RuntimeException {
    public NotRetryableException(String message) {
        super(message);
    }

    public NotRetryableException(Throwable throwable){
        super(throwable);
    }
}
