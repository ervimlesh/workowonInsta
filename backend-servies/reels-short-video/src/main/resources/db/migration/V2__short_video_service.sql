CREATE TABLE short_videos (
    id BINARY(16) NOT NULL PRIMARY KEY,
    owner_id BINARY(16) NOT NULL,
    media_id BINARY(16) NOT NULL,
    caption VARCHAR(2200) NOT NULL,
    sound_id BINARY(16) NULL,
    duration_ms INT NOT NULL,
    visibility VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    processing_job_id BINARY(16) NULL,
    media_ready BOOLEAN NOT NULL DEFAULT FALSE,
    manifest_path VARCHAR(1024) NULL,
    idempotency_key VARCHAR(128) NULL,
    published_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_short_video_media UNIQUE (media_id),
    CONSTRAINT uq_short_video_owner_idempotency UNIQUE (owner_id, idempotency_key),
    CONSTRAINT ck_short_video_duration CHECK (duration_ms > 0),
    CONSTRAINT ck_short_video_visibility CHECK (visibility IN ('PUBLIC', 'PRIVATE')),
    CONSTRAINT ck_short_video_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'DELETED')),
    INDEX ix_short_video_owner_status_published (owner_id, status, published_at),
    INDEX ix_short_video_status_published (status, published_at),
    INDEX ix_short_video_processing_job (processing_job_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE video_sounds (
    id BINARY(16) NOT NULL PRIMARY KEY,
    owner_id BINARY(16) NULL,
    title VARCHAR(150) NOT NULL,
    source_type VARCHAR(20) NOT NULL,
    media_id BINARY(16) NULL,
    rights_status VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_video_sound_source CHECK (source_type IN ('ORIGINAL', 'LICENSED')),
    CONSTRAINT ck_video_sound_rights CHECK (rights_status IN ('PENDING', 'CLEARED', 'REVOKED')),
    INDEX ix_video_sound_rights_created (rights_status, created_at),
    INDEX ix_video_sound_owner (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE short_videos
    ADD CONSTRAINT fk_short_video_sound FOREIGN KEY (sound_id) REFERENCES video_sounds(id);

CREATE TABLE video_view_events (
    id BINARY(16) NOT NULL PRIMARY KEY,
    video_id BINARY(16) NOT NULL,
    viewer_id BINARY(16) NULL,
    session_id BINARY(16) NOT NULL,
    watch_ms INT NOT NULL,
    completed BOOLEAN NOT NULL,
    event_at DATETIME(3) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    event_bucket BIGINT NOT NULL,
    CONSTRAINT ck_video_view_watch_ms CHECK (watch_ms >= 0),
    CONSTRAINT fk_video_view_video FOREIGN KEY (video_id) REFERENCES short_videos(id),
    CONSTRAINT uq_video_view_idempotency UNIQUE (video_id, idempotency_key),
    CONSTRAINT uq_video_view_session_bucket UNIQUE (video_id, session_id, event_bucket),
    INDEX ix_video_view_event (video_id, event_at),
    INDEX ix_video_viewer_event (viewer_id, event_at),
    INDEX ix_video_view_session_event (session_id, event_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE short_video_outbox (
    id BINARY(16) NOT NULL PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    topic VARCHAR(249) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    published_at DATETIME(3) NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    last_error VARCHAR(1000) NULL,
    INDEX ix_short_video_outbox_pending (published_at, next_attempt_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
