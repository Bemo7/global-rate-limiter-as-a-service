package com.bemojr.core.exception;

public class RetryableException extends RuntimeException {
    public RetryableException(String message) {
        super(message);
    }

    public RetryableException(Throwable throwable){
        super(throwable);
    }
}
