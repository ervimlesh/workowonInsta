package in.india.social.feedtimeline.controller.response;

import java.time.Instant;
import java.util.List;

public record FeedPageResponse(List<Item> items, String nextCursor, boolean hasMore) {
    public record Item(
            String postId,
            String authorId,
            String displayName,
            String handle,
            String caption,
            String postType,
            String visibility,
            List<Media> media,
            List<String> hashtags,
            Instant publishedAt,
            double score,
            String explanation) {
    }

    public record Media(String mediaId, int sortOrder, String altText) {
    }
}
