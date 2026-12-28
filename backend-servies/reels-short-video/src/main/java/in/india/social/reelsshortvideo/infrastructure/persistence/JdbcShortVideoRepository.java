package in.india.social.reelsshortvideo.infrastructure.persistence;

import in.india.social.reelsshortvideo.domain.ShortVideo;
import in.india.social.reelsshortvideo.domain.ShortVideoException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcShortVideoRepository implements ShortVideoRepository {
    private static final RowMapper<ShortVideo> VIDEO_ROW = JdbcShortVideoRepository::mapVideo;
    private static final RowMapper<VideoSound> SOUND_ROW = JdbcShortVideoRepository::mapSound;
    private final JdbcTemplate jdbc;

    public JdbcShortVideoRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public ShortVideo create(UUID ownerId, UUID mediaId, String caption, UUID soundId, int durationMs,
            String visibility, String idempotencyKey) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO short_videos
                    (id, owner_id, media_id, caption, sound_id, duration_ms, visibility, status,
                     idempotency_key, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, UUID_TO_BIN(?), ?, ?, 'DRAFT',
                        ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                """, id.toString(), ownerId.toString(), mediaId.toString(), caption,
                soundId == null ? null : soundId.toString(), durationMs, visibility, idempotencyKey);
        return find(id).orElseThrow();
    }

    @Override
    public Optional<ShortVideo> find(UUID videoId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, BIN_TO_UUID(media_id) media_id,
                       caption, BIN_TO_UUID(sound_id) sound_id, duration_ms, visibility, status,
                       BIN_TO_UUID(processing_job_id) processing_job_id, media_ready, manifest_path,
                       published_at, created_at
                FROM short_videos WHERE id = UUID_TO_BIN(?)
                """, VIDEO_ROW, videoId.toString()).stream().findFirst();
    }

    @Override
    public Optional<ShortVideo> findByOwnerAndIdempotencyKey(UUID ownerId, String key) {
        if (key == null) return Optional.empty();
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, BIN_TO_UUID(media_id) media_id,
                       caption, BIN_TO_UUID(sound_id) sound_id, duration_ms, visibility, status,
                       BIN_TO_UUID(processing_job_id) processing_job_id, media_ready, manifest_path,
                       published_at, created_at
                FROM short_videos WHERE owner_id = UUID_TO_BIN(?) AND idempotency_key = ?
                """, VIDEO_ROW, ownerId.toString(), key).stream().findFirst();
    }

    @Override
    public List<ShortVideo> publicFeed(int limit, int offset) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, BIN_TO_UUID(media_id) media_id,
                       caption, BIN_TO_UUID(sound_id) sound_id, duration_ms, visibility, status,
                       BIN_TO_UUID(processing_job_id) processing_job_id, media_ready, manifest_path,
                       published_at, created_at
                FROM short_videos
                WHERE status = 'PUBLISHED' AND visibility = 'PUBLIC' AND media_ready = TRUE
                  AND manifest_path IS NOT NULL
                ORDER BY published_at DESC, id DESC LIMIT ? OFFSET ?
                """, VIDEO_ROW, limit, offset);
    }

    @Override
    @Transactional
    public void markMediaReady(UUID mediaId, UUID processingJobId, String manifestPath, Integer durationMs) {
        if (manifestPath == null || manifestPath.isBlank()) {
            throw new ShortVideoException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "MediaReady did not include the VIDEO_HLS_MASTER variant.");
        }
        jdbc.update("""
                UPDATE short_videos
                SET media_ready = TRUE, processing_job_id = UUID_TO_BIN(?), manifest_path = ?,
                    duration_ms = CASE WHEN ? > 0 THEN ? ELSE duration_ms END,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE media_id = UUID_TO_BIN(?) AND status <> 'DELETED'
                """, processingJobId.toString(), manifestPath,
                durationMs == null ? 0 : durationMs, durationMs == null ? 0 : durationMs, mediaId.toString());
    }

    @Override
    @Transactional
    public ShortVideo publish(UUID videoId, UUID ownerId) {
        ShortVideo video = find(videoId).orElseThrow(() -> notFound("Video not found."));
        if (!video.ownerId().equals(ownerId)) {
            throw new ShortVideoException(HttpStatus.FORBIDDEN, "Only the video owner may publish it.");
        }
        if ("PUBLISHED".equals(video.status())) return video;
        if (!"DRAFT".equals(video.status())) {
            throw new ShortVideoException(HttpStatus.CONFLICT, "Only a draft video can be published.");
        }
        if (!video.mediaReady() || video.processingJobId() == null || video.manifestPath() == null) {
            throw new ShortVideoException(HttpStatus.CONFLICT, "Video processing has not completed.");
        }
        int changed = jdbc.update("""
                UPDATE short_videos SET status = 'PUBLISHED', published_at = UTC_TIMESTAMP(3),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND owner_id = UUID_TO_BIN(?) AND status = 'DRAFT' AND media_ready = TRUE
                """, videoId.toString(), ownerId.toString());
        if (changed != 1) throw new ShortVideoException(HttpStatus.CONFLICT, "Video changed while publishing.");
        ShortVideo published = find(videoId).orElseThrow();
        insertOutbox("ShortVideoPublished", videoId, publishedPayload(published));
        return published;
    }

    @Override
    @Transactional
    public ShortVideo delete(UUID videoId, UUID ownerId) {
        ShortVideo video = find(videoId).orElseThrow(() -> notFound("Video not found."));
        if (!video.ownerId().equals(ownerId)) {
            throw new ShortVideoException(HttpStatus.FORBIDDEN, "Only the video owner may delete it.");
        }
        if ("DELETED".equals(video.status())) return video;
        jdbc.update("""
                UPDATE short_videos SET status = 'DELETED', updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND owner_id = UUID_TO_BIN(?) AND status <> 'DELETED'
                """, videoId.toString(), ownerId.toString());
        insertOutbox("ShortVideoDeleted", videoId,
                java.util.Map.of("videoId", videoId.toString(), "ownerId", ownerId.toString()));
        return find(videoId).orElseThrow();
    }

    @Override
    public boolean soundCanBeUsed(UUID soundId, UUID ownerId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM video_sounds
                WHERE id = UUID_TO_BIN(?) AND rights_status = 'CLEARED'
                  AND (owner_id IS NULL OR owner_id = UUID_TO_BIN(?))
                """, Integer.class, soundId.toString(), ownerId.toString()) > 0;
    }

    @Override
    public List<VideoSound> listClearedSounds(int limit, int offset) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, title, source_type,
                       BIN_TO_UUID(media_id) media_id, rights_status, created_at
                FROM video_sounds WHERE rights_status = 'CLEARED'
                ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, SOUND_ROW, limit, offset);
    }

    @Override
    @Transactional
    public VideoSound createSound(UUID ownerId, String title, String sourceType, UUID mediaId) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO video_sounds
                    (id, owner_id, title, source_type, media_id, rights_status, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UUID_TO_BIN(?), 'PENDING',
                        UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                """, id.toString(), ownerId.toString(), title, sourceType,
                mediaId == null ? null : mediaId.toString());
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, title, source_type,
                       BIN_TO_UUID(media_id) media_id, rights_status, created_at
                FROM video_sounds WHERE id = UUID_TO_BIN(?)
                """, SOUND_ROW, id.toString()).getFirst();
    }

    @Override
    @Transactional
    public VideoSound updateSoundRights(UUID soundId, String rightsStatus) {
        int changed = jdbc.update("""
                UPDATE video_sounds SET rights_status = ?, updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?)
                """, rightsStatus, soundId.toString());
        if (changed == 0) throw notFound("Sound not found.");
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(owner_id) owner_id, title, source_type,
                       BIN_TO_UUID(media_id) media_id, rights_status, created_at
                FROM video_sounds WHERE id = UUID_TO_BIN(?)
                """, SOUND_ROW, soundId.toString()).getFirst();
    }

    @Override
    @Transactional
    public int recordView(ShortVideo video, UUID viewerId, UUID sessionId, int watchMs,
            boolean completed, String idempotencyKey, long bucket) {
        try {
            int inserted = jdbc.update("""
                    INSERT INTO video_view_events
                        (id, video_id, viewer_id, session_id, watch_ms, completed, event_at,
                         idempotency_key, event_bucket)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?,
                            UTC_TIMESTAMP(3), ?, ?)
                    """, UUID.randomUUID().toString(), video.id().toString(),
                    viewerId == null ? null : viewerId.toString(), sessionId.toString(),
                    watchMs, completed, idempotencyKey, bucket);
            if (inserted == 1) {
                java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
                payload.put("videoId", video.id().toString());
                payload.put("ownerId", video.ownerId().toString());
                payload.put("sessionId", sessionId.toString());
                payload.put("watchMs", watchMs);
                payload.put("completed", completed);
                if (viewerId != null) payload.put("viewerId", viewerId.toString());
                insertOutbox("ShortVideoViewed", video.id(), payload);
            }
            return inserted;
        } catch (DuplicateKeyException duplicate) {
            return 0;
        }
    }

    @Override
    public boolean hasSessionViewInLastMinute(UUID videoId, UUID sessionId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM video_view_events
                WHERE video_id = UUID_TO_BIN(?) AND session_id = UUID_TO_BIN(?)
                  AND event_at >= UTC_TIMESTAMP(3) - INTERVAL 1 MINUTE
                """, Integer.class, videoId.toString(), sessionId.toString());
        return count != null && count >= 10;
    }

    private void insertOutbox(String eventType, UUID aggregateId, Object payload) {
        try {
            String json = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(payload);
            jdbc.update("""
                    INSERT INTO short_video_outbox
                        (id, aggregate_id, topic, event_type, payload, created_at, next_attempt_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                    """, UUID.randomUUID().toString(), aggregateId.toString(),
                    "short-video.events", eventType, json);
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalStateException("Could not serialize short-video outbox event.", exception);
        }
    }

    private java.util.Map<String, Object> publishedPayload(ShortVideo video) {
        return java.util.Map.of(
                "videoId", video.id().toString(),
                "ownerId", video.ownerId().toString(),
                "mediaId", video.mediaId().toString(),
                "caption", video.caption(),
                "durationMs", video.durationMs(),
                "visibility", video.visibility(),
                "publishedAt", video.publishedAt().toString());
    }

    private static ShortVideo mapVideo(ResultSet rs, int row) throws SQLException {
        return new ShortVideo(
                uuid(rs.getString("id")), uuid(rs.getString("owner_id")), uuid(rs.getString("media_id")),
                rs.getString("caption"), uuid(rs.getString("sound_id")), rs.getInt("duration_ms"),
                rs.getString("visibility"), rs.getString("status"), uuid(rs.getString("processing_job_id")),
                rs.getBoolean("media_ready"), rs.getString("manifest_path"),
                instant(rs.getTimestamp("published_at")), instant(rs.getTimestamp("created_at")));
    }

    private static VideoSound mapSound(ResultSet rs, int row) throws SQLException {
        return new VideoSound(uuid(rs.getString("id")), uuid(rs.getString("owner_id")), rs.getString("title"),
                rs.getString("source_type"), uuid(rs.getString("media_id")), rs.getString("rights_status"),
                instant(rs.getTimestamp("created_at")));
    }

    private static UUID uuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    private static ShortVideoException notFound(String message) {
        return new ShortVideoException(HttpStatus.NOT_FOUND, message);
    }
}
