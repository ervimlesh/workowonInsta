ALTER TABLE posts
    ADD COLUMN location_code VARCHAR(30) NULL,
    ADD COLUMN comments_policy VARCHAR(20) NOT NULL DEFAULT 'EVERYONE',
    ADD COLUMN deleted_at DATETIME(6) NULL,
    ADD KEY ix_updated_at (updated_at);

ALTER TABLE post_mentions
    DROP INDEX ix_mention,
    ADD COLUMN mentioned_user_id_text VARCHAR(64) NULL;

UPDATE post_mentions
SET mentioned_user_id_text = LOWER(HEX(mentioned_user_id));

ALTER TABLE post_mentions
    DROP COLUMN mentioned_user_id,
    CHANGE COLUMN mentioned_user_id_text mentioned_user_id VARCHAR(64) NOT NULL,
    ADD KEY ix_mention (mentioned_user_id, post_id),
    ADD UNIQUE KEY uq_post_mention_position (post_id, mentioned_user_id, start_offset);

CREATE TABLE post_hashtags (
    post_id BINARY(16) NOT NULL,
    hashtag VARCHAR(64) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (post_id, hashtag),
    KEY ix_hashtag (hashtag, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE post_outbox (
    id BINARY(16) NOT NULL PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6) NULL,
    KEY ix_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
