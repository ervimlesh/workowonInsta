package in.india.social.likereaction.controller;

import in.india.social.likereaction.application.ReactionService;
import in.india.social.likereaction.controller.request.SetReactionRequest;
import in.india.social.likereaction.controller.response.ReactionResponse;
import in.india.social.likereaction.controller.response.ReactionSummaryResponse;
import in.india.social.likereaction.controller.response.ReactionTypeResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1")
public class LikeReactionController {
    private final ReactionService service;

    public LikeReactionController(ReactionService service) {
        this.service = service;
    }

    @PutMapping("/posts/{postId}/reaction")
    public ReactionResponse setReaction(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody SetReactionRequest request) {
        return service.setReaction(
                jwt.getClaimAsString("userId"),
                postId,
                request.reactionType(),
                idempotencyKey,
                jwt.getTokenValue());
    }

    @DeleteMapping("/posts/{postId}/reaction")
    public ResponseEntity<Void> removeReaction(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        service.removeReaction(jwt.getClaimAsString("userId"), postId, idempotencyKey, jwt.getTokenValue());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/posts/{postId}/reactions/summary")
    public ReactionSummaryResponse summary(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId) {
        return service.summary(postId, jwt.getTokenValue());
    }

    @GetMapping("/posts/{postId}/reactions/me")
    public ResponseEntity<ReactionResponse> myReaction(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @Pattern(regexp = UUID_PATTERN) String postId) {
        return service.myReaction(jwt.getClaimAsString("userId"), postId, jwt.getTokenValue())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/reactions/types")
    public List<ReactionTypeResponse> reactionTypes() {
        return service.reactionTypes();
    }

    @GetMapping({"/like-reaction/capabilities", "/reactions/capabilities"})
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "like-reaction",
                "status", "ACTIVE",
                "responsibility", "Idempotent user-post reactions, hot counters and engagement events.");
    }

    private static final String UUID_PATTERN =
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$";
}
