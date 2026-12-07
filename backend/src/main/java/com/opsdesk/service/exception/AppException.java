package com.opsdesk.service.exception;

import org.springframework.http.HttpStatus;

/**
 * Domain-level exception that the global handler renders as
 * a Problem Details response. Use this when you want a specific
 * status code (e.g. 404, 409) without needing a new exception type.
 */
public class AppException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public AppException(HttpStatus status, String title, String message) {
        super(message);
        this.status = status;
        this.title = title;
    }

    public static AppException notFound(String resource) {
        return new AppException(HttpStatus.NOT_FOUND, "Not Found", resource + " was not found.");
    }

    public static AppException conflict(String message) {
        return new AppException(HttpStatus.CONFLICT, "Conflict", message);
    }

    public static AppException badRequest(String message) {
        return new AppException(HttpStatus.BAD_REQUEST, "Bad Request", message);
    }

    public static AppException forbidden(String message) {
        return new AppException(HttpStatus.FORBIDDEN, "Forbidden", message);
    }

    public HttpStatus getStatus() { return status; }
    public String getTitle() { return title; }
}
