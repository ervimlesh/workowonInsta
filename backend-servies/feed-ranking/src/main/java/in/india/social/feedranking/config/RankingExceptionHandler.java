package in.india.social.feedranking.config;

import in.india.social.feedranking.domain.RankingException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class RankingExceptionHandler {
    @ExceptionHandler(RankingException.class)
    public ResponseEntity<Map<String, String>> handleRankingException(RankingException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of("error", exception.status().getReasonPhrase(), "message", exception.getMessage()));
    }
}
