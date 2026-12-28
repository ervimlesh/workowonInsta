package in.india.social.reelsshortvideo.domain;

import java.time.Instant;
import java.util.UUID;

public record ShortVideo(
        UUID id,
        UUID ownerId,
        UUID mediaId,
        String caption,
        UUID soundId,
        int durationMs,
        String visibility,
        String status,
        UUID processingJobId,
        boolean mediaReady,
        String manifestPath,
        Instant publishedAt,
        Instant createdAt) {

    public boolean isPlayableBy(UUID callerId) {
        return "PUBLISHED".equals(status)
                && ("PUBLIC".equals(visibility) || ownerId.equals(callerId));
    }
}
