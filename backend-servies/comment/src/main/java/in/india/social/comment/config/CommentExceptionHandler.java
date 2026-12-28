package in.india.social.comment.config;

import in.india.social.comment.domain.CommentException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class CommentExceptionHandler {
    @ExceptionHandler(CommentException.class)
    public ResponseEntity<Map<String, String>> handle(CommentException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of("error", exception.status().getReasonPhrase(), "message", exception.getMessage()));
    }
}
