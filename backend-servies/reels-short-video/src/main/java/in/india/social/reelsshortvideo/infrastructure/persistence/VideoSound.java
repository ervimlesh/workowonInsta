package in.india.social.reelsshortvideo.infrastructure.persistence;

import java.time.Instant;
import java.util.UUID;

public record VideoSound(UUID id, UUID ownerId, String title, String sourceType,
        UUID mediaId, String rightsStatus, Instant createdAt) {
}
