package in.india.social.feedtimeline.config;

import in.india.social.feedtimeline.domain.FeedException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class FeedExceptionHandler {
    @ExceptionHandler(FeedException.class)
    public ResponseEntity<Map<String, String>> handleFeedException(FeedException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of("error", exception.status().getReasonPhrase(), "message", exception.getMessage()));
    }
}
