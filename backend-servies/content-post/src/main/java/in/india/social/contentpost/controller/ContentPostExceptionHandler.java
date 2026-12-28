package in.india.social.contentpost.controller;

import in.india.social.contentpost.business.ContentPostException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ContentPostExceptionHandler {
    @ExceptionHandler(ContentPostException.class)
    public ResponseEntity<ProblemDetail> handleContentPostException(ContentPostException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case INVALID_USER_ID, INVALID_POST_ID, INVALID_CAPTION, INVALID_METADATA, INVALID_MENTION ->
                    HttpStatus.BAD_REQUEST;
            case POST_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case POST_NOT_PUBLISHABLE -> HttpStatus.CONFLICT;
            case MEDIA_NOT_READY, MODERATION_REJECTED -> HttpStatus.UNPROCESSABLE_ENTITY;
            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
        };
        return ResponseEntity.status(status)
                .body(ProblemDetail.forStatusAndDetail(status, exception.getMessage()));
    }
}
