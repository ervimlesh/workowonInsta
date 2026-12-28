package in.india.social.reelsshortvideo.application;

import in.india.social.reelsshortvideo.domain.ShortVideo;
import in.india.social.reelsshortvideo.domain.ShortVideoException;
import in.india.social.reelsshortvideo.infrastructure.client.MediaProcessingClient;
import in.india.social.reelsshortvideo.infrastructure.client.MediaUploadClient;
import in.india.social.reelsshortvideo.infrastructure.client.ModerationClient;
import in.india.social.reelsshortvideo.infrastructure.persistence.ShortVideoRepository;
import in.india.social.reelsshortvideo.infrastructure.persistence.VideoSound;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShortVideoService {
    private final ShortVideoRepository videos;
    private final MediaUploadClient mediaUpload;
    private final MediaProcessingClient mediaProcessing;
    private final ModerationClient moderation;
    private final String cdnBaseUrl;
    private final int minimumWatchMs;
    private final int maximumWatchMs;
    private final int sessionLimit;

    public ShortVideoService(ShortVideoRepository videos, MediaUploadClient mediaUpload,
            MediaProcessingClient mediaProcessing, ModerationClient moderation,
            @Value("${app.cdn-base-url:}") String cdnBaseUrl,
            @Value("${app.views.min-watch-ms:1000}") int minimumWatchMs,
            @Value("${app.views.max-watch-ms:3600000}") int maximumWatchMs,
            @Value("${app.views.session-limit-per-minute:10}") int sessionLimit) {
        this.videos = videos;
        this.mediaUpload = mediaUpload;
        this.mediaProcessing = mediaProcessing;
        this.moderation = moderation;
        this.cdnBaseUrl = cdnBaseUrl == null ? "" : cdnBaseUrl.replaceAll("/$", "");
        this.minimumWatchMs = minimumWatchMs;
        this.maximumWatchMs = maximumWatchMs;
        this.sessionLimit = sessionLimit;
    }

    @Transactional
    public ShortVideo create(UUID ownerId, String bearer, CreateVideo request, String idempotencyKey) {
        if (request.durationMs() < 1 || request.durationMs() > 180_000) {
            throw new ShortVideoException(HttpStatus.BAD_REQUEST, "Short video duration must be between 1 ms and 180 seconds.");
        }
        if (!List.of("PUBLIC", "PRIVATE").contains(request.visibility())) {
            throw new ShortVideoException(HttpStatus.BAD_REQUEST, "Visibility must be PUBLIC or PRIVATE.");
        }
        if (idempotencyKey != null) {
            var existing = videos.findByOwnerAndIdempotencyKey(ownerId, idempotencyKey);
            if (existing.isPresent()) return existing.get();
        }
        var media = mediaUpload.status(request.mediaId().toString(), bearer);
        if (media == null || !media.isReadyVideo(request.mediaId().toString())) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Media must be uploaded, clean, published, and a video before creating a reel.");
        }
        if (request.soundId() != null && !videos.soundCanBeUsed(request.soundId(), ownerId)) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Sound rights are not cleared for this creator.");
        }
        return videos.create(ownerId, request.mediaId(), request.caption(), request.soundId(),
                request.durationMs(), request.visibility(), idempotencyKey);
    }

    public ShortVideo get(UUID id, UUID callerId) {
        ShortVideo video = videos.find(id).orElseThrow(() -> notFound("Video not found."));
        if (!video.isPlayableBy(callerId) || !video.mediaReady() || video.manifestPath() == null) {
            throw notFound("Video not found.");
        }
        return video;
    }

    public List<ShortVideo> feed(int limit, int offset) {
        return videos.publicFeed(Math.min(Math.max(limit, 1), 100), Math.max(offset, 0));
    }

    @Transactional
    public ShortVideo publish(UUID id, UUID ownerId, String bearer) {
        ShortVideo video = videos.find(id).orElseThrow(() -> notFound("Video not found."));
        if (!video.ownerId().equals(ownerId)) throw new ShortVideoException(HttpStatus.FORBIDDEN, "Only the owner can publish this video.");
        var media = mediaUpload.status(video.mediaId().toString(), bearer);
        if (media == null || !media.isReadyVideo(video.mediaId().toString())) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY, "Media is not ready or has failed safety scanning.");
        }
        if (video.processingJobId() == null) {
            throw new ShortVideoException(HttpStatus.CONFLICT, "Video processing has not completed.");
        }
        var job = mediaProcessing.status(video.processingJobId().toString(), bearer);
        if (job == null || !job.completedFor(video.processingJobId().toString(), video.mediaId().toString())) {
            throw new ShortVideoException(HttpStatus.CONFLICT, "Video processing has not completed successfully.");
        }
        if (video.soundId() != null && !videos.soundCanBeUsed(video.soundId(), ownerId)) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY, "Sound rights are no longer cleared.");
        }
        var decision = moderation.check(ownerId.toString(), id.toString(), video.caption(), bearer);
        if (decision == null || !decision.approved()) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY, "Video did not pass moderation.");
        }
        return videos.publish(id, ownerId);
    }

    public ViewResult view(UUID id, UUID viewerId, UUID sessionId, int watchMs, boolean completed, String key) {
        ShortVideo video = videos.find(id).orElseThrow(() -> notFound("Video not found."));
        if (!video.isPlayableBy(viewerId) || !video.mediaReady()) throw notFound("Video not found.");
        if (watchMs < 0 || watchMs > maximumWatchMs) throw new ShortVideoException(HttpStatus.BAD_REQUEST, "watchMs is outside the accepted range.");
        if (key == null || key.isBlank()) throw new ShortVideoException(HttpStatus.BAD_REQUEST, "Idempotency-Key is required.");
        if (watchMs < minimumWatchMs) return new ViewResult(false, "WATCH_TOO_SHORT", Instant.now());
        if (videos.hasSessionViewInLastMinute(id, sessionId)) {
            throw new ShortVideoException(HttpStatus.TOO_MANY_REQUESTS, "Session view rate limit exceeded.");
        }
        boolean accepted = videos.recordView(video, viewerId, sessionId, watchMs, completed, key,
                Instant.now().getEpochSecond() / 60) > 0;
        return new ViewResult(accepted, accepted ? "ACCEPTED" : "DUPLICATE", Instant.now());
    }

    public List<VideoSound> sounds(int limit, int offset) { return videos.listClearedSounds(Math.min(Math.max(limit, 1), 100), Math.max(offset, 0)); }
    public VideoSound createSound(UUID owner, CreateSound request) {
        if (!List.of("ORIGINAL", "LICENSED").contains(request.sourceType())) {
            throw new ShortVideoException(HttpStatus.BAD_REQUEST, "Sound sourceType must be ORIGINAL or LICENSED.");
        }
        return videos.createSound(owner, request.title(), request.sourceType(), request.mediaId());
    }
    public VideoSound setSoundRights(UUID soundId, String rightsStatus) {
        if (!List.of("PENDING", "CLEARED", "REVOKED").contains(rightsStatus)) throw new ShortVideoException(HttpStatus.BAD_REQUEST, "Invalid rights status.");
        return videos.updateSoundRights(soundId, rightsStatus);
    }

    private static ShortVideoException notFound(String message) { return new ShortVideoException(HttpStatus.NOT_FOUND, message); }

    public String playbackUrl(ShortVideo video) {
        String manifest = video.manifestPath();
        if (manifest == null) return null;
        if (manifest.startsWith("https://") || manifest.startsWith("http://")) return manifest;
        return cdnBaseUrl.isBlank() ? manifest : cdnBaseUrl + "/" + manifest.replaceFirst("^/", "");
    }

    public record CreateVideo(UUID mediaId, String caption, UUID soundId, int durationMs, String visibility) {}
    public record CreateSound(String title, String sourceType, UUID mediaId) {}
    public record ViewResult(boolean accepted, String reason, Instant recordedAt) {}
}
