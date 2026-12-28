CREATE TABLE post_moderation_decisions (
    id BINARY(16) NOT NULL PRIMARY KEY,
    post_id BINARY(16) NOT NULL,
    author_id VARCHAR(64) NOT NULL,
    decision VARCHAR(16) NOT NULL,
    reason_code VARCHAR(48) NOT NULL,
    caption_sha256 CHAR(64) NOT NULL,
    decided_at DATETIME(6) NOT NULL,
    KEY ix_post_moderation_post (post_id, decided_at),
    KEY ix_post_moderation_author (author_id, decided_at),
    KEY ix_post_moderation_status (decision, decided_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
