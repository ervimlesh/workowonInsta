package in.india.social.contentpost.dto;

import java.time.Instant;
import java.util.List;

import in.india.social.contentpost.domain.CommentsPolicy;
import in.india.social.contentpost.domain.PostStatus;
import in.india.social.contentpost.domain.PostVisibility;

public record PostResponse(String id, String authorId, String caption, String postType,
        PostVisibility visibility, PostStatus status, String locationCode, CommentsPolicy commentsPolicy,
        List<Media> media, List<Mention> mentions, List<String> hashtags,
        Instant publishedAt, Instant createdAt, Instant updatedAt, Instant deletedAt) {

    public record Media(String mediaId, int sortOrder, String altText) {
    }

    public record Mention(String userId, int startOffset, int endOffset) {
    }
}
