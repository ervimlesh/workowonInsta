ALTER TABLE processing_jobs
    CHANGE COLUMN input_key source_key VARCHAR(1024) NOT NULL,
    ADD COLUMN source_bucket VARCHAR(100) NOT NULL DEFAULT '',
    ADD COLUMN mime_type VARCHAR(150) NOT NULL DEFAULT 'application/octet-stream',
    ADD COLUMN source_size_bytes BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN checksum_sha256 CHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN next_attempt_at DATETIME(3) NULL,
    ADD COLUMN started_at DATETIME(3) NULL,
    ADD COLUMN completed_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE processing_jobs
SET next_attempt_at = created_at;

ALTER TABLE processing_jobs
    MODIFY next_attempt_at DATETIME(3) NOT NULL,
    DROP INDEX ix_job_status,
    ADD UNIQUE KEY uq_processing_job_media_type (media_id, job_type),
    ADD KEY ix_job_status_next_attempt (status, next_attempt_at),
    ADD KEY ix_job_media_created (media_id, created_at);

CREATE TABLE media_variants (
    id BINARY(16) NOT NULL PRIMARY KEY,
    media_id BINARY(16) NOT NULL,
    variant_code VARCHAR(40) NOT NULL,
    s3_key VARCHAR(1024) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    width INT NULL,
    height INT NULL,
    bitrate_kbps INT NULL,
    duration_ms BIGINT NULL,
    size_bytes BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_media_variant_code (media_id, variant_code),
    KEY ix_media_variant_media (media_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE media_processing_outbox (
    id BINARY(16) NOT NULL PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    topic VARCHAR(150) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    KEY ix_processing_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
