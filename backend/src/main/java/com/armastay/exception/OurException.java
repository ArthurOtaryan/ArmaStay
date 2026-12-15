package com.armastay.exception;

public class OurException extends RuntimeException {

    private final int statusCode;

    public OurException(String message) {
        this(message, 404);
    }

    public OurException(String message, int statusCode) {
        super(message);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
