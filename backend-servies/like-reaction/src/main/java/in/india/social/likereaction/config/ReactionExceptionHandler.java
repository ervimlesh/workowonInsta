package in.india.social.likereaction.config;

import in.india.social.likereaction.domain.ReactionException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ReactionExceptionHandler {
    @ExceptionHandler(ReactionException.class)
    public ResponseEntity<Map<String, String>> handle(ReactionException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of("error", exception.status().getReasonPhrase(), "message", exception.getMessage()));
    }
}
