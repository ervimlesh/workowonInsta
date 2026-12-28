package in.india.social.comment.controller;

import in.india.social.comment.application.CommentService;
import in.india.social.comment.controller.request.ModerateCommentRequest;
import in.india.social.comment.controller.response.CommentModerationResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/comments")
public class InternalCommentController {
    private static final String UUID_PATTERN =
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
    private final CommentService service;

    public InternalCommentController(CommentService service) {
        this.service = service;
    }

    @PostMapping("/{commentId}/moderation")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERADMIN')")
    @ResponseStatus(HttpStatus.OK)
    public CommentModerationResponse moderate(
            @PathVariable @Pattern(regexp = UUID_PATTERN) String commentId,
            @Valid @RequestBody ModerateCommentRequest request) {
        service.moderate(commentId, request.status(), request.reason());
        return new CommentModerationResponse(commentId, request.status());
    }
}
