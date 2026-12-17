package io.github.eksllbrsxx.ledger.common;

import org.springframework.http.HttpStatus;

/**
 * A request that can't be done for a business reason, such as an email that is already taken.
 * {@link ApiExceptionHandler} turns it into a ProblemDetails response with this status, title and detail.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String title;

    public ApiException(HttpStatus status, String title, String detail) {
        super(detail);
        this.status = status;
        this.title = title;
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "Not found", what + " was not found.");
    }

    public static ApiException conflict(String title, String detail) {
        return new ApiException(HttpStatus.CONFLICT, title, detail);
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }
}
