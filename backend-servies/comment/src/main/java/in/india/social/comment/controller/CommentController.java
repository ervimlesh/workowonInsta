package in.india.social.comment.controller;

import in.india.social.comment.application.CommentService;
import in.india.social.comment.controller.request.CreateCommentRequest;
import in.india.social.comment.controller.request.EditCommentRequest;
import in.india.social.comment.controller.request.ReportCommentRequest;
import in.india.social.comment.controller.response.CommentPageResponse;
import in.india.social.comment.controller.response.CommentResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1")
public class CommentController {
    private static final String UUID_PATTERN =
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
    private final CommentService service;

    public CommentController(CommentService service) {
        this.service = service;
    }

    @PostMapping("/posts/{postId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId,
            @Valid @RequestBody CreateCommentRequest request) {
        return service.create(
                jwt.getClaimAsString("userId"),
                postId,
                request.parentCommentId(),
                request.body(),
                jwt.getTokenValue());
    }

    @GetMapping("/posts/{postId}/comments")
    public CommentPageResponse list(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId,
            @RequestParam(required = false) @Size(max = 512) String cursor,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int limit) {
        return service.list(jwt.getClaimAsString("userId"), postId, cursor, limit, jwt.getTokenValue());
    }

    @PatchMapping("/comments/{commentId}")
    public CommentResponse edit(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String commentId,
            @Valid @RequestBody EditCommentRequest request) {
        return service.edit(jwt.getClaimAsString("userId"), commentId, request.body(), jwt.getTokenValue());
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String commentId) {
        service.delete(jwt.getClaimAsString("userId"), commentId);
    }

    @PostMapping("/comments/{commentId}/reports")
    public ResponseEntity<Map<String, String>> report(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String commentId,
            @Valid @RequestBody ReportCommentRequest request) {
        boolean created = service.report(
                jwt.getClaimAsString("userId"),
                commentId,
                request.reason(),
                request.details(),
                jwt.getTokenValue());
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK)
                .body(Map.of("commentId", commentId, "status", created ? "REPORTED" : "ALREADY_REPORTED"));
    }

    @GetMapping("/comment/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "comment",
                "status", "ACTIVE",
                "responsibility", "Policy-gated comments, bounded replies, mentions, moderation and cursor pagination.");
    }
}
