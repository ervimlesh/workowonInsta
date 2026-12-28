package in.india.social.searchdiscovery.controller.response;

import java.time.Instant;
import java.util.List;

public record PostSearchResponse(
        String postId,
        String authorId,
        String caption,
        String visibility,
        Instant publishedAt,
        List<String> hashtags,
        List<MediaItem> media) {
    public PostSearchResponse {
        hashtags = hashtags == null ? List.of() : List.copyOf(hashtags);
        media = media == null ? List.of() : List.copyOf(media);
    }

    public record MediaItem(String mediaId, int sortOrder, String altText) {
    }
}
