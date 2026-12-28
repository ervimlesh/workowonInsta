package in.india.social.searchdiscovery.domain;

import org.springframework.http.HttpStatus;

public class SearchException extends RuntimeException {
    private final HttpStatus status;

    public SearchException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public SearchException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
