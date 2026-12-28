package in.india.social.feedranking.domain;

import org.springframework.http.HttpStatus;

public class RankingException extends RuntimeException {
    private final HttpStatus status;

    public RankingException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public RankingException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
