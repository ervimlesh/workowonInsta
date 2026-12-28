package in.india.social.reelsshortvideo.controller;

import in.india.social.reelsshortvideo.domain.ShortVideoException;
import java.time.Instant;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ShortVideoException.class)
    ResponseEntity<?> domain(ShortVideoException exception) {
        return ResponseEntity.status(exception.status()).body(Map.of("timestamp", Instant.now(), "status", exception.status().value(), "error", exception.getMessage()));
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> validation(MethodArgumentNotValidException exception) {
        return ResponseEntity.badRequest().body(Map.of("timestamp", Instant.now(), "status", 400, "error", "Request validation failed."));
    }
}
