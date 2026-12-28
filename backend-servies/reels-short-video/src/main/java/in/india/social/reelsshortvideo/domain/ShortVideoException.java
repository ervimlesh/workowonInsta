package in.india.social.reelsshortvideo.domain;

import org.springframework.http.HttpStatus;

public class ShortVideoException extends RuntimeException {
    private final HttpStatus status;

    public ShortVideoException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public ShortVideoException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
