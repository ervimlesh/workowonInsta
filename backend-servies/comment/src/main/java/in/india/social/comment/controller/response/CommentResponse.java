package in.india.social.comment.controller.response;

import java.time.Instant;
import java.util.List;

public record CommentResponse(
        String id,
        String postId,
        String authorId,
        String parentCommentId,
        String body,
        String status,
        int depth,
        int replyCount,
        List<String> mentions,
        Instant createdAt,
        Instant updatedAt) {
    public CommentResponse {
        mentions = List.copyOf(mentions);
    }
}
