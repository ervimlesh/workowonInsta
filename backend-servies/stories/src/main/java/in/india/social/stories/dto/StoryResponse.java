package in.india.social.stories.dto;

import in.india.social.stories.domain.AudiencePolicy;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record StoryResponse(
        UUID storyId,
        UUID ownerId,
        AudiencePolicy audiencePolicy,
        String status,
        Instant createdAt,
        Instant expiresAt,
        List<StoryItemResponse> items,
        long viewCount) {
    public record StoryItemResponse(UUID itemId, UUID mediaId, int position, String caption) {
    }
}
