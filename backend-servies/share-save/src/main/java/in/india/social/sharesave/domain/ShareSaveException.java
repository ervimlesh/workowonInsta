package in.india.social.sharesave.domain;

import org.springframework.http.HttpStatus;

public class ShareSaveException extends RuntimeException {
    private final HttpStatus status;

    public ShareSaveException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public ShareSaveException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
