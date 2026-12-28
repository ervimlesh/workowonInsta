package in.india.social.comment.domain;

import org.springframework.http.HttpStatus;

public class CommentException extends RuntimeException {
    private final HttpStatus status;

    public CommentException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public CommentException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
