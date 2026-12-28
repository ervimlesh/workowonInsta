ALTER TABLE upload_sessions
    ADD COLUMN owner_id BINARY(16) NULL,
    ADD COLUMN s3_bucket VARCHAR(100) NOT NULL DEFAULT '',
    ADD COLUMN s3_object_key VARCHAR(1024) NOT NULL DEFAULT '',
    ADD COLUMN mime_type VARCHAR(150) NOT NULL DEFAULT 'application/octet-stream',
    ADD COLUMN expected_size BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN checksum_sha256 CHAR(64) NOT NULL DEFAULT '',
    ADD COLUMN upload_mode VARCHAR(20) NOT NULL DEFAULT 'LEGACY',
    ADD COLUMN created_at DATETIME(3) NULL,
    ADD COLUMN updated_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE upload_sessions
SET owner_id = UNHEX(REPEAT('00', 16)),
    created_at = COALESCE(completed_at, expires_at),
    updated_at = COALESCE(completed_at, expires_at),
    status = 'EXPIRED'
WHERE owner_id IS NULL;

UPDATE upload_sessions
SET s3_bucket = 'legacy',
    s3_object_key = CONCAT('legacy/', BIN_TO_UUID(id))
WHERE s3_bucket = '' AND s3_object_key = '';

ALTER TABLE upload_sessions
    MODIFY owner_id BINARY(16) NOT NULL,
    MODIFY created_at DATETIME(3) NOT NULL,
    MODIFY updated_at DATETIME(3) NOT NULL,
    ADD KEY ix_upload_owner_status_created (owner_id, status, created_at),
    ADD KEY ix_upload_status_expires (status, expires_at),
    ADD UNIQUE KEY uq_upload_s3_object (s3_bucket, s3_object_key(640));

ALTER TABLE media_assets
    ADD COLUMN s3_original_key VARCHAR(1024) NULL,
    ADD COLUMN scan_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN lifecycle_status VARCHAR(20) NOT NULL DEFAULT 'QUARANTINED',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE media_assets
SET s3_original_key = object_key,
    scan_status = CASE WHEN upload_status = 'READY' THEN 'CLEAN' ELSE 'PENDING' END,
    lifecycle_status = CASE WHEN upload_status = 'READY' THEN 'PUBLISHED' ELSE 'QUARANTINED' END;

ALTER TABLE media_assets
    MODIFY s3_original_key VARCHAR(1024) NOT NULL,
    ADD KEY ix_media_lifecycle_created (lifecycle_status, created_at);

CREATE TABLE media_upload_outbox (
    id BINARY(16) NOT NULL PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    KEY ix_media_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
