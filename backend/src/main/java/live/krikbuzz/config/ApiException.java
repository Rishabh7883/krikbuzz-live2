package live.krikbuzz.config;

import org.springframework.http.HttpStatus;

/** An error meant for the client: an HTTP status, a stable code for programs, and a sentence for people. */
public class ApiException extends RuntimeException {
    public final HttpStatus status;
    public final String code;
    /** Seconds for the Retry-After header, or 0 for none. */
    public final long retryAfter;

    public ApiException(HttpStatus status, String code, String message) {
        this(status, code, message, 0);
    }

    private ApiException(HttpStatus status, String code, String message, long retryAfter) {
        super(message);
        this.status = status;
        this.code = code;
        this.retryAfter = retryAfter;
    }

    public static ApiException tooFast(String message, long waitMs) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "rate_limited", message, (waitMs + 999) / 1000);
    }

    public static ApiException notFound(String what) {
        return new ApiException(HttpStatus.NOT_FOUND, "not_found", what + " was not found.");
    }
}
