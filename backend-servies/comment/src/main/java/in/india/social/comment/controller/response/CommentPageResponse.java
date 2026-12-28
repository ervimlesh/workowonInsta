package in.india.social.comment.controller.response;

import java.util.List;

public record CommentPageResponse(List<CommentResponse> items, String nextCursor, boolean hasMore) {
    public CommentPageResponse {
        items = List.copyOf(items);
    }
}
