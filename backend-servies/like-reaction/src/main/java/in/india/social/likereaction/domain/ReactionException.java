package in.india.social.likereaction.domain;

import org.springframework.http.HttpStatus;

public class ReactionException extends RuntimeException {
    private final HttpStatus status;

    public ReactionException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public ReactionException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
