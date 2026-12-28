package in.india.social.socialgraph.controller;

import in.india.social.socialgraph.business.SocialGraphException;
import in.india.social.socialgraph.business.SocialGraphException.Reason;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SocialGraphExceptionHandler {
    @ExceptionHandler(SocialGraphException.class)
    public ResponseEntity<ProblemDetail> handleSocialGraphException(SocialGraphException exception) {
        HttpStatus status = switch (exception.getReason()) {
            case INVALID_USER_ID, INVALID_SUGGESTION_REQUEST, SELF_RELATIONSHIP -> HttpStatus.BAD_REQUEST;
            case BLOCKED -> HttpStatus.CONFLICT;
            case REQUEST_NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        return ResponseEntity.status(status)
                .body(ProblemDetail.forStatusAndDetail(status, exception.getMessage()));
    }
}
