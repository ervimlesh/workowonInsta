package in.india.social.searchdiscovery.config;

import in.india.social.searchdiscovery.domain.SearchException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SearchExceptionHandler {
    @ExceptionHandler(SearchException.class)
    public ResponseEntity<Map<String, String>> handle(SearchException exception) {
        return ResponseEntity.status(exception.status())
                .body(Map.of("error", exception.status().getReasonPhrase(), "message", exception.getMessage()));
    }
}
