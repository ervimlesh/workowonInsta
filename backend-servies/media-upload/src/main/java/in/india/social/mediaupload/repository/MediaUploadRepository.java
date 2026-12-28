package in.india.social.mediaupload.repository;

import java.util.Optional;
import java.util.UUID;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Repository
public class MediaUploadRepository {
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public MediaUploadRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public void insert(Asset asset) {
        jdbcTemplate.update("""
                INSERT INTO local_media_assets
                    (id, owner_id, object_key, mime_type, size_bytes, upload_status, created_at)
                VALUES (UUID_TO_BIN(?), ?, ?, ?, ?, 'READY', UTC_TIMESTAMP(6))
                """,
                asset.id().toString(),
                asset.ownerId(),
                asset.objectKey(),
                asset.mimeType(),
                asset.sizeBytes());
    }

    public Optional<Asset> findById(String mediaId) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, owner_id, object_key, mime_type, size_bytes, upload_status
                FROM local_media_assets
                WHERE id = UUID_TO_BIN(?)
                """,
                (resultSet, rowNumber) -> new Asset(
                        UUID.fromString(resultSet.getString("id")),
                        resultSet.getString("owner_id"),
                        resultSet.getString("object_key"),
                        resultSet.getString("mime_type"),
                        resultSet.getLong("size_bytes"),
                        resultSet.getString("upload_status")),
                mediaId).stream().findFirst();
    }

    @Transactional
    public void createSession(UploadSession session) {
        jdbcTemplate.update("""
                INSERT INTO upload_sessions
                    (id, media_id, s3_upload_id, owner_id, s3_bucket, s3_object_key,
                     mime_type, expected_size, checksum_sha256, upload_mode, expires_at,
                     completed_at, status, created_at, updated_at, version)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, UUID_TO_BIN(?), ?, ?, ?, ?, ?, ?,
                        ?, NULL, 'INITIATED', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3), 0)
                """,
                session.uploadId().toString(),
                session.mediaId().toString(),
                session.multipartId(),
                session.ownerId().toString(),
                session.bucket(),
                session.objectKey(),
                session.mimeType(),
                session.expectedSize(),
                session.checksumSha256(),
                session.uploadMode(),
                java.sql.Timestamp.from(session.expiresAt()));
        insertOutbox("MediaUploadInitiated", session.mediaId(), Map.of(
                "uploadId", session.uploadId().toString(),
                "mediaId", session.mediaId().toString(),
                "ownerId", session.ownerId().toString(),
                "s3Bucket", session.bucket(),
                "s3ObjectKey", session.objectKey(),
                "mimeType", session.mimeType(),
                "expectedSize", session.expectedSize(),
                "checksumSha256", session.checksumSha256(),
                "uploadMode", session.uploadMode(),
                "expiresAt", session.expiresAt().toString()));
    }

    public Optional<UploadSession> findOwnedSession(UUID uploadId, UUID ownerId) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, BIN_TO_UUID(owner_id) AS owner_id,
                       s3_bucket, s3_object_key, s3_upload_id, mime_type, expected_size,
                       checksum_sha256, upload_mode, status, expires_at
                FROM upload_sessions
                WHERE id = UUID_TO_BIN(?) AND owner_id = UUID_TO_BIN(?)
                """, uploadSessionMapper(), uploadId.toString(), ownerId.toString()).stream().findFirst();
    }

    @Transactional
    public void completeSession(UploadSession session) {
        int updated = jdbcTemplate.update("""
                UPDATE upload_sessions
                SET status = 'COMPLETED', completed_at = UTC_TIMESTAMP(3),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'INITIATED'
                """, session.uploadId().toString());
        if (updated != 1) {
            throw new IllegalStateException("Upload session is no longer active.");
        }
        jdbcTemplate.update("""
                INSERT INTO media_assets
                    (id, owner_id, bucket_name, object_key, s3_original_key, mime_type,
                     size_bytes, checksum_sha256, upload_status, visibility, scan_status,
                     lifecycle_status, created_at, updated_at, version)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, ?, ?, ?, 'SCANNING',
                        'PRIVATE', 'PENDING', 'QUARANTINED', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3), 0)
                """,
                session.mediaId().toString(),
                session.ownerId().toString(),
                session.bucket(),
                session.objectKey(),
                session.objectKey(),
                session.mimeType(),
                session.expectedSize(),
                session.checksumSha256());
        insertOutbox("MediaUploadCompleted", session.mediaId(), Map.of(
                "uploadId", session.uploadId().toString(),
                "mediaId", session.mediaId().toString(),
                "ownerId", session.ownerId().toString(),
                "s3Bucket", session.bucket(),
                "s3ObjectKey", session.objectKey(),
                "mimeType", session.mimeType(),
                "sizeBytes", session.expectedSize(),
                "checksumSha256", session.checksumSha256(),
                "scanStatus", "PENDING",
                "lifecycleStatus", "QUARANTINED"));
    }

    @Transactional
    public void rejectSession(UUID uploadId, UUID mediaId, String reason) {
        int updated = jdbcTemplate.update("""
                UPDATE upload_sessions
                SET status = 'REJECTED', updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'INITIATED'
                """, uploadId.toString());
        if (updated == 1) {
                    insertOutbox("MediaRejected", mediaId, Map.of(
                            "uploadId", uploadId.toString(),
                            "mediaId", mediaId.toString(),
                            "reason", reason));
        }
    }

    @Transactional
    public void abortSession(UUID uploadId) {
        jdbcTemplate.update("""
                UPDATE upload_sessions
                SET status = 'ABORTED', updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'INITIATED'
                """, uploadId.toString());
    }

    public java.util.List<UploadSession> findExpiredSessions(int limit) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, BIN_TO_UUID(owner_id) AS owner_id,
                       s3_bucket, s3_object_key, s3_upload_id, mime_type, expected_size,
                       checksum_sha256, upload_mode, status, expires_at
                FROM upload_sessions
                WHERE status IN ('INITIATED', 'ABORTED') AND expires_at <= UTC_TIMESTAMP(3)
                ORDER BY expires_at
                LIMIT ?
                """, uploadSessionMapper(), limit);
    }

    @Transactional
    public void expireSession(UploadSession session) {
        int updated = jdbcTemplate.update("""
                UPDATE upload_sessions
                SET status = CASE WHEN status = 'INITIATED' THEN 'EXPIRED' ELSE 'CLEANED' END,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status IN ('INITIATED', 'ABORTED')
                """, session.uploadId().toString());
        if (updated == 1 && "INITIATED".equals(session.status())) {
            insertOutbox("MediaRejected", session.mediaId(), Map.of(
                    "uploadId", session.uploadId().toString(),
                    "mediaId", session.mediaId().toString(),
                    "reason", "Upload session expired."));
        }
    }

    public Optional<MediaStatus> findOwnedMedia(UUID mediaId, UUID ownerId) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, upload_status, scan_status, lifecycle_status,
                       mime_type, size_bytes, checksum_sha256, created_at
                FROM media_assets
                WHERE id = UUID_TO_BIN(?) AND owner_id = UUID_TO_BIN(?)
                """,
                (resultSet, rowNumber) -> new MediaStatus(
                        UUID.fromString(resultSet.getString("id")),
                        resultSet.getString("upload_status"),
                        resultSet.getString("scan_status"),
                        resultSet.getString("lifecycle_status"),
                        resultSet.getString("mime_type"),
                        resultSet.getLong("size_bytes"),
                        resultSet.getString("checksum_sha256"),
                        resultSet.getTimestamp("created_at").toInstant()),
                mediaId.toString(), ownerId.toString()).stream().findFirst();
    }

    @Transactional
    public void updateScanStatus(UUID mediaId, String scanStatus, boolean accepted, String rejectionReason) {
        int updated = jdbcTemplate.update("""
                UPDATE media_assets
                SET scan_status = ?, lifecycle_status = ?, upload_status = ?,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND scan_status = 'PENDING'
                """,
                scanStatus,
                accepted ? "PUBLISHED" : "REJECTED",
                accepted ? "READY" : "REJECTED",
                mediaId.toString());
        if (updated == 1 && !accepted) {
            insertOutbox("MediaRejected", mediaId,
                    Map.of(
                            "mediaId", mediaId.toString(),
                            "reason", rejectionReason));
        }
    }

    public java.util.List<OutboxEvent> findPendingOutbox(int limit) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id,
                       event_type, CAST(payload AS CHAR) AS payload
                FROM media_upload_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """,
                (resultSet, rowNumber) -> new OutboxEvent(
                        UUID.fromString(resultSet.getString("id")),
                        UUID.fromString(resultSet.getString("aggregate_id")),
                        resultSet.getString("event_type"),
                        resultSet.getString("payload")),
                limit);
    }

    public void markOutboxPublished(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE media_upload_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    private void insertOutbox(String eventType, UUID aggregateId, Object payload) {
        final String serializedPayload;
        try {
            serializedPayload = objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize media event payload.", exception);
        }
        jdbcTemplate.update("""
                INSERT INTO media_upload_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(3))
                """, UUID.randomUUID().toString(), aggregateId.toString(), eventType, serializedPayload);
    }

    private RowMapper<UploadSession> uploadSessionMapper() {
        return (resultSet, rowNumber) -> new UploadSession(
                UUID.fromString(resultSet.getString("id")),
                UUID.fromString(resultSet.getString("media_id")),
                UUID.fromString(resultSet.getString("owner_id")),
                resultSet.getString("s3_bucket"),
                resultSet.getString("s3_object_key"),
                resultSet.getString("s3_upload_id"),
                resultSet.getString("mime_type"),
                resultSet.getLong("expected_size"),
                resultSet.getString("checksum_sha256"),
                resultSet.getString("upload_mode"),
                resultSet.getString("status"),
                resultSet.getTimestamp("expires_at").toInstant());
    }

    public record Asset(
            UUID id,
            String ownerId,
            String objectKey,
            String mimeType,
            long sizeBytes,
            String status) {
    }

    public record UploadSession(
            UUID uploadId,
            UUID mediaId,
            UUID ownerId,
            String bucket,
            String objectKey,
            String multipartId,
            String mimeType,
            long expectedSize,
            String checksumSha256,
            String uploadMode,
            String status,
            java.time.Instant expiresAt) {
    }

    public record MediaStatus(
            UUID mediaId,
            String status,
            String scanStatus,
            String lifecycleStatus,
            String mimeType,
            long sizeBytes,
            String checksumSha256,
            java.time.Instant createdAt) {
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
    }
}
