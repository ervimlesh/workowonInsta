package in.india.social.likereaction.controller.response;

import java.time.Instant;

public record ReactionResponse(
        String postId,
        String userId,
        String reactionType,
        Instant createdAt,
        Instant updatedAt) {
}
