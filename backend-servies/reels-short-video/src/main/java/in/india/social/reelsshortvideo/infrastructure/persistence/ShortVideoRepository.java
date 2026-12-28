package in.india.social.reelsshortvideo.infrastructure.persistence;

import in.india.social.reelsshortvideo.domain.ShortVideo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShortVideoRepository {
    ShortVideo create(UUID ownerId, UUID mediaId, String caption, UUID soundId, int durationMs,
            String visibility, String idempotencyKey);

    Optional<ShortVideo> find(UUID videoId);

    Optional<ShortVideo> findByOwnerAndIdempotencyKey(UUID ownerId, String idempotencyKey);

    List<ShortVideo> publicFeed(int limit, int offset);

    void markMediaReady(UUID mediaId, UUID processingJobId, String manifestPath, Integer durationMs);

    ShortVideo publish(UUID videoId, UUID ownerId);

    ShortVideo delete(UUID videoId, UUID ownerId);

    boolean soundCanBeUsed(UUID soundId, UUID ownerId);

    List<VideoSound> listClearedSounds(int limit, int offset);

    VideoSound createSound(UUID ownerId, String title, String sourceType, UUID mediaId);

    VideoSound updateSoundRights(UUID soundId, String rightsStatus);

    int recordView(ShortVideo video, UUID viewerId, UUID sessionId, int watchMs,
            boolean completed, String idempotencyKey, long bucket);

    boolean hasSessionViewInLastMinute(UUID videoId, UUID sessionId);
}
