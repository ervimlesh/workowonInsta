CREATE TABLE local_media_assets (
    id BINARY(16) NOT NULL PRIMARY KEY,
    owner_id VARCHAR(64) NOT NULL,
    object_key VARCHAR(255) NOT NULL UNIQUE,
    mime_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    upload_status VARCHAR(24) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    KEY ix_local_media_owner (owner_id, created_at),
    KEY ix_local_media_status (upload_status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
