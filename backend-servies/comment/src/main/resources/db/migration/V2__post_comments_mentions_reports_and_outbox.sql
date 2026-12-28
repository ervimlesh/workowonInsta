ALTER TABLE comments
    DROP INDEX ix_target,
    DROP INDEX ix_parent,
    DROP INDEX ix_author,
    RENAME COLUMN target_id TO post_id,
    DROP COLUMN target_type,
    DROP COLUMN like_count,
    ADD COLUMN author_identity_id VARCHAR(64) NULL,
    ADD COLUMN reply_count INT NOT NULL DEFAULT 0,
    ADD COLUMN depth TINYINT UNSIGNED NOT NULL DEFAULT 0,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE comments
    MODIFY COLUMN status VARCHAR(20) NOT NULL,
    MODIFY COLUMN created_at DATETIME(3) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(3) NOT NULL,
    MODIFY COLUMN deleted_at DATETIME(3) NULL,
    ADD KEY ix_comment_post_status_created (post_id, status, created_at, id),
    ADD KEY ix_comment_parent_created (parent_comment_id, created_at),
    ADD KEY ix_comment_author_created (author_id, created_at);

UPDATE comments SET author_identity_id = BIN_TO_UUID(author_id);

ALTER TABLE comments
    MODIFY COLUMN author_identity_id VARCHAR(64) NOT NULL;

ALTER TABLE comment_mentions
    DROP INDEX ix_comment_mention,
    ADD COLUMN start_offset INT NULL,
    ADD COLUMN end_offset INT NULL,
    ADD COLUMN mentioned_identity_id VARCHAR(64) NULL;

UPDATE comment_mentions
SET start_offset = 0,
    end_offset = 1,
    mentioned_identity_id = BIN_TO_UUID(mentioned_user_id);

DELETE duplicate_mention
FROM comment_mentions duplicate_mention
JOIN comment_mentions keeper
  ON keeper.comment_id = duplicate_mention.comment_id
 AND keeper.mentioned_user_id = duplicate_mention.mentioned_user_id
 AND keeper.id < duplicate_mention.id;

ALTER TABLE comment_mentions
    MODIFY COLUMN start_offset INT NOT NULL,
    MODIFY COLUMN end_offset INT NOT NULL,
    MODIFY COLUMN mentioned_identity_id VARCHAR(64) NOT NULL,
    ADD UNIQUE KEY uq_comment_mention_offset (comment_id, mentioned_user_id, start_offset),
    ADD KEY ix_comment_mention_user_comment (mentioned_user_id, comment_id);

CREATE TABLE comment_cursors (
    id BINARY(16) PRIMARY KEY,
    post_id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    cursor_token_hash CHAR(64) NOT NULL,
    last_created_at DATETIME(3) NOT NULL,
    last_comment_id BINARY(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    expires_at DATETIME(3) NOT NULL,
    KEY ix_comment_cursor_owner (post_id, user_id, cursor_token_hash),
    KEY ix_comment_cursor_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE comment_reports (
    id BINARY(16) PRIMARY KEY,
    comment_id BINARY(16) NOT NULL,
    reporter_id BINARY(16) NOT NULL,
    reason VARCHAR(40) NOT NULL,
    details VARCHAR(1000) NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uq_comment_reporter (comment_id, reporter_id),
    KEY ix_comment_report_status_created (status, created_at),
    KEY ix_comment_reporter_created (reporter_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE comment_outbox (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    KEY ix_comment_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
