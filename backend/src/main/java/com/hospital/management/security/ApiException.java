package com.hospital.management.security;

public class ApiException extends RuntimeException {
    private final int statusCode;

    public ApiException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public ApiException(String message) {
        this(400, message);
    }

    public int getStatusCode() {
        return statusCode;
    }
}
