ALTER TABLE feed_entries
    RENAME COLUMN viewer_id TO recipient_user_id,
    ADD COLUMN published_at DATETIME(3) NULL,
    ADD COLUMN score DECIMAL(12,6) NOT NULL DEFAULT 0,
    ADD COLUMN created_at DATETIME(3) NULL,
    ADD COLUMN updated_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE feed_entries
SET published_at = inserted_at,
    created_at = inserted_at,
    updated_at = inserted_at;

ALTER TABLE feed_entries
    MODIFY COLUMN source_type VARCHAR(20) NOT NULL,
    MODIFY COLUMN score DECIMAL(12,6) NOT NULL DEFAULT 0,
    MODIFY COLUMN inserted_at DATETIME(3) NOT NULL,
    MODIFY COLUMN published_at DATETIME(3) NOT NULL,
    MODIFY COLUMN created_at DATETIME(3) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(3) NOT NULL,
    DROP INDEX ix_feed_cursor,
    ADD KEY ix_feed_recipient_cursor (recipient_user_id, published_at, id),
    ADD KEY ix_feed_author_published (author_id, published_at);

ALTER TABLE feed_cursors
    RENAME COLUMN viewer_id TO user_id,
    ADD COLUMN cursor_token_hash CHAR(64) NULL,
    ADD COLUMN last_post_id BINARY(16) NULL,
    ADD COLUMN expires_at DATETIME(3) NULL,
    ADD COLUMN updated_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE feed_cursors
SET last_seen_at = COALESCE(last_seen_at, created_at),
    cursor_token_hash = SHA2(cursor_token, 256),
    last_post_id = UUID_TO_BIN('00000000-0000-0000-0000-000000000000'),
    expires_at = created_at,
    updated_at = created_at;

ALTER TABLE feed_cursors
    MODIFY COLUMN last_seen_at DATETIME(3) NOT NULL,
    MODIFY COLUMN created_at DATETIME(3) NOT NULL,
    MODIFY COLUMN cursor_token_hash CHAR(64) NOT NULL,
    MODIFY COLUMN last_post_id BINARY(16) NOT NULL,
    MODIFY COLUMN expires_at DATETIME(3) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(3) NOT NULL,
    DROP COLUMN cursor_token,
    DROP INDEX ix_cursor_user,
    ADD KEY ix_feed_cursor_user_seen (user_id, last_seen_at),
    ADD KEY ix_feed_cursor_lookup (user_id, cursor_token_hash);

CREATE TABLE feed_published_posts (
    post_id BINARY(16) PRIMARY KEY,
    author_id BINARY(16) NOT NULL,
    published_at DATETIME(3) NOT NULL,
    deleted_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    KEY ix_published_author_time (author_id, published_at, post_id),
    KEY ix_published_time (published_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE feed_follow_edges (
    follower_user_id BINARY(16) NOT NULL,
    followee_user_id BINARY(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (follower_user_id, followee_user_id),
    KEY ix_feed_followee_follower (followee_user_id, follower_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE feed_blocks (
    blocker_user_id BINARY(16) NOT NULL,
    blocked_user_id BINARY(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (blocker_user_id, blocked_user_id),
    KEY ix_feed_blocked_user (blocked_user_id, blocker_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE feed_user_privacy (
    user_id BINARY(16) PRIMARY KEY,
    private_account BOOLEAN NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE feed_processed_events (
    event_id BINARY(16) PRIMARY KEY,
    processed_at DATETIME(3) NOT NULL,
    KEY ix_feed_processed_at (processed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE feed_outbox (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    KEY ix_feed_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
