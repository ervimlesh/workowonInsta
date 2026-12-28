package in.india.social.mediaprocessing.repository;

import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.domain.ProcessingResult;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Repository
public class ProcessingRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public ProcessingRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public UUID enqueue(ProcessingJob incoming) {
        try {
            jdbc.update("""
                    INSERT INTO processing_jobs
                        (id, media_id, job_type, status, attempt_count, source_key, source_bucket,
                         mime_type, source_size_bytes, checksum_sha256, next_attempt_at,
                         created_at, updated_at, version)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, 'QUEUED', 0, ?, ?, ?, ?, ?,
                            UTC_TIMESTAMP(3), UTC_TIMESTAMP(3), UTC_TIMESTAMP(3), 0)
                    """,
                    incoming.id().toString(),
                    incoming.mediaId().toString(),
                    incoming.jobType(),
                    incoming.sourceKey(),
                    incoming.sourceBucket(),
                    incoming.mimeType(),
                    incoming.sourceSizeBytes(),
                    incoming.checksumSha256());
            return incoming.id();
        } catch (DuplicateKeyException duplicate) {
            String existingId = jdbc.queryForObject("""
                    SELECT BIN_TO_UUID(id) FROM processing_jobs
                    WHERE media_id = UUID_TO_BIN(?) AND job_type = ?
                    """, String.class, incoming.mediaId().toString(), incoming.jobType());
            return UUID.fromString(existingId);
        }
    }

    public Optional<ProcessingJob> findById(UUID jobId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, job_type, status,
                       attempt_count, source_bucket, source_key, mime_type, source_size_bytes,
                       checksum_sha256, next_attempt_at, started_at, completed_at, error_code
                FROM processing_jobs
                WHERE id = UUID_TO_BIN(?)
                """, jobMapper(), jobId.toString()).stream().findFirst();
    }

    @Transactional
    public Optional<ProcessingJob> claimNextJob() {
        List<ProcessingJob> due = jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, job_type, status,
                       attempt_count, source_bucket, source_key, mime_type, source_size_bytes,
                       checksum_sha256, next_attempt_at, started_at, completed_at, error_code
                FROM processing_jobs
                WHERE status IN ('QUEUED', 'RETRY_WAIT') AND next_attempt_at <= UTC_TIMESTAMP(3)
                ORDER BY next_attempt_at, created_at
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """, jobMapper());
        if (due.isEmpty()) {
            return Optional.empty();
        }
        ProcessingJob job = due.getFirst();
        int updated = jdbc.update("""
                UPDATE processing_jobs
                SET status = 'PROCESSING', attempt_count = attempt_count + 1,
                    started_at = UTC_TIMESTAMP(3), updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status IN ('QUEUED', 'RETRY_WAIT')
                """, job.id().toString());
        if (updated != 1) {
            return Optional.empty();
        }
        insertOutbox("media.events", "MediaProcessingStarted", job.mediaId(), Map.of(
                "jobId", job.id().toString(),
                "mediaId", job.mediaId().toString(),
                "jobType", job.jobType(),
                "attempt", job.attemptCount() + 1));
        return Optional.of(new ProcessingJob(
                job.id(), job.mediaId(), job.jobType(), "PROCESSING", job.attemptCount() + 1,
                job.sourceBucket(), job.sourceKey(), job.mimeType(), job.sourceSizeBytes(),
                job.checksumSha256(), job.nextAttemptAt(), Instant.now(), null, null));
    }

    @Transactional
    public void complete(ProcessingJob job, ProcessingResult result, String renditionBucket) {
        String manifest = serialize(result.metadata());
        int updated = jdbc.update("""
                UPDATE processing_jobs
                SET status = 'COMPLETED', completed_at = UTC_TIMESTAMP(3), updated_at = UTC_TIMESTAMP(3),
                    output_manifest = ?, error_code = NULL, version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'PROCESSING'
                """, manifest, job.id().toString());
        if (updated != 1) {
            throw new IllegalStateException("Processing job is no longer claimed.");
        }
        List<Map<String, Object>> eventVariants = new ArrayList<>();
        for (ProcessedVariant variant : result.variants()) {
            jdbc.update("""
                    INSERT INTO media_variants
                        (id, media_id, variant_code, s3_key, mime_type, width, height,
                         bitrate_kbps, duration_ms, size_bytes, created_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3))
                    ON DUPLICATE KEY UPDATE s3_key = VALUES(s3_key), mime_type = VALUES(mime_type),
                        width = VALUES(width), height = VALUES(height), bitrate_kbps = VALUES(bitrate_kbps),
                        duration_ms = VALUES(duration_ms), size_bytes = VALUES(size_bytes)
                    """,
                    UUID.randomUUID().toString(),
                    job.mediaId().toString(),
                    variant.variantCode(),
                    variant.s3Key(),
                    variant.mimeType(),
                    variant.width(),
                    variant.height(),
                    variant.bitrateKbps(),
                    variant.durationMs(),
                    variant.sizeBytes());
            eventVariants.add(variantPayload(variant));
        }
        Map<String, Object> readyPayload = new LinkedHashMap<>();
        readyPayload.put("jobId", job.id().toString());
        readyPayload.put("mediaId", job.mediaId().toString());
        readyPayload.put("s3Bucket", renditionBucket);
        readyPayload.put("variants", eventVariants);
        readyPayload.put("metadata", result.metadata());
        insertOutbox("media.events", "MediaReady", job.mediaId(), readyPayload);
        insertOutbox("media.processing.results", "MediaScanResult", job.mediaId(), Map.of(
                "mediaId", job.mediaId().toString(),
                "scanStatus", "CLEAN"));
    }

    @Transactional
    public boolean retryOrFail(ProcessingJob job, String errorCode, String message, int maxAttempts) {
        if (job.attemptCount() >= maxAttempts) {
            fail(job, errorCode, message);
            return false;
        }
        int backoffSeconds = Math.min(3600, 1 << Math.min(job.attemptCount(), 11));
        jdbc.update("""
                UPDATE processing_jobs
                SET status = 'RETRY_WAIT', next_attempt_at = DATE_ADD(UTC_TIMESTAMP(3), INTERVAL ? SECOND),
                    started_at = NULL, updated_at = UTC_TIMESTAMP(3), error_code = ?, version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'PROCESSING'
                """, backoffSeconds, errorCode, job.id().toString());
        return true;
    }

    @Transactional
    public int recoverStaleJobs(int leaseSeconds, int maxAttempts) {
        List<ProcessingJob> stale = jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, job_type, status,
                       attempt_count, source_bucket, source_key, mime_type, source_size_bytes,
                       checksum_sha256, next_attempt_at, started_at, completed_at, error_code
                FROM processing_jobs
                WHERE status = 'PROCESSING'
                  AND started_at <= DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? SECOND)
                ORDER BY started_at
                LIMIT 100
                FOR UPDATE SKIP LOCKED
                """, jobMapper(), leaseSeconds);
        for (ProcessingJob job : stale) {
            if (job.attemptCount() >= maxAttempts) {
                fail(job, "WORKER_LEASE_EXPIRED", "Processing worker did not finish before its lease expired.");
            } else {
                retryOrFail(job, "WORKER_LEASE_EXPIRED", "Processing worker did not finish before its lease expired.", maxAttempts);
            }
        }
        return stale.size();
    }

    @Transactional
    public void fail(ProcessingJob job, String errorCode, String message) {
        int updated = jdbc.update("""
                UPDATE processing_jobs
                SET status = 'FAILED', completed_at = UTC_TIMESTAMP(3), updated_at = UTC_TIMESTAMP(3),
                    error_code = ?, version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status = 'PROCESSING'
                """, errorCode, job.id().toString());
        if (updated == 1) {
            String safeMessage = message == null || message.isBlank() ? errorCode : message.substring(0, Math.min(message.length(), 500));
            insertOutbox("media.events", "MediaFailed", job.mediaId(), Map.of(
                    "jobId", job.id().toString(),
                    "mediaId", job.mediaId().toString(),
                    "errorCode", errorCode,
                    "message", safeMessage));
            insertOutbox("media.processing.results", "MediaScanResult", job.mediaId(), Map.of(
                    "mediaId", job.mediaId().toString(),
                    "scanStatus", "REJECTED",
                    "reason", errorCode));
        }
    }

    @Transactional
    public RetryResult retry(UUID mediaId) {
        ProcessingJob job = jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(media_id) AS media_id, job_type, status,
                       attempt_count, source_bucket, source_key, mime_type, source_size_bytes,
                       checksum_sha256, next_attempt_at, started_at, completed_at, error_code
                FROM processing_jobs
                WHERE media_id = UUID_TO_BIN(?)
                ORDER BY created_at DESC
                LIMIT 1
                FOR UPDATE
                """, jobMapper(), mediaId.toString()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Processing job not found."));
        if (!"FAILED".equals(job.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only failed jobs can be replayed.");
        }
        jdbc.update("""
                UPDATE processing_jobs
                SET status = 'QUEUED', attempt_count = 0, next_attempt_at = UTC_TIMESTAMP(3),
                    started_at = NULL, completed_at = NULL, error_code = NULL, output_manifest = NULL,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?)
                """, job.id().toString());
        return new RetryResult(job.id(), "QUEUED");
    }

    public List<OutboxEvent> findPendingOutbox(int limit) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id,
                       topic, event_type, CAST(payload AS CHAR) AS payload
                FROM media_processing_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """,
                (resultSet, row) -> new OutboxEvent(
                        UUID.fromString(resultSet.getString("id")),
                        UUID.fromString(resultSet.getString("aggregate_id")),
                        resultSet.getString("topic"),
                        resultSet.getString("event_type"),
                        resultSet.getString("payload")),
                limit);
    }

    public void markPublished(UUID eventId) {
        jdbc.update("""
                UPDATE media_processing_outbox
                SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    private Map<String, Object> variantPayload(ProcessedVariant variant) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("variantCode", variant.variantCode());
        payload.put("s3Key", variant.s3Key());
        payload.put("mimeType", variant.mimeType());
        payload.put("width", variant.width());
        payload.put("height", variant.height());
        payload.put("bitrateKbps", variant.bitrateKbps());
        payload.put("durationMs", variant.durationMs());
        payload.put("sizeBytes", variant.sizeBytes());
        return payload;
    }

    private void insertOutbox(String topic, String eventType, UUID aggregateId, Object payload) {
        jdbc.update("""
                INSERT INTO media_processing_outbox
                    (id, aggregate_id, topic, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, UTC_TIMESTAMP(3))
                """,
                UUID.randomUUID().toString(),
                aggregateId.toString(),
                topic,
                eventType,
                serialize(payload));
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not serialize media processing data.", exception);
        }
    }

    private RowMapper<ProcessingJob> jobMapper() {
        return (resultSet, row) -> new ProcessingJob(
                UUID.fromString(resultSet.getString("id")),
                UUID.fromString(resultSet.getString("media_id")),
                resultSet.getString("job_type"),
                resultSet.getString("status"),
                resultSet.getInt("attempt_count"),
                resultSet.getString("source_bucket"),
                resultSet.getString("source_key"),
                resultSet.getString("mime_type"),
                resultSet.getLong("source_size_bytes"),
                resultSet.getString("checksum_sha256"),
                toInstant(resultSet.getTimestamp("next_attempt_at")),
                toInstant(resultSet.getTimestamp("started_at")),
                toInstant(resultSet.getTimestamp("completed_at")),
                resultSet.getString("error_code"));
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String topic, String eventType, String payload) {
    }

    public record RetryResult(UUID jobId, String status) {
    }
}
