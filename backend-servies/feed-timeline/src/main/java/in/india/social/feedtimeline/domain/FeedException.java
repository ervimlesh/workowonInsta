package in.india.social.feedtimeline.domain;

import org.springframework.http.HttpStatus;

public class FeedException extends RuntimeException {
    private final HttpStatus status;

    public FeedException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public FeedException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
