ALTER TABLE reactions
    DROP INDEX uq_reaction,
    DROP INDEX ix_target,
    RENAME COLUMN actor_id TO user_id,
    RENAME COLUMN target_id TO post_id,
    DROP COLUMN target_type,
    ADD COLUMN updated_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE reactions SET updated_at = created_at;

ALTER TABLE reactions
    MODIFY COLUMN reaction_type VARCHAR(24) NOT NULL,
    MODIFY COLUMN created_at DATETIME(3) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(3) NOT NULL,
    ADD UNIQUE KEY uq_reaction_user_post (user_id, post_id),
    ADD KEY ix_reaction_post_type_created (post_id, reaction_type, created_at),
    ADD KEY ix_reaction_user_created (user_id, created_at);

CREATE TABLE reaction_counters_v2 (
    post_id BINARY(16) PRIMARY KEY,
    like_count BIGINT NOT NULL DEFAULT 0,
    other_count BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    KEY ix_reaction_counter_updated (updated_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO reaction_counters_v2 (post_id, like_count, other_count, updated_at)
SELECT target_id,
       SUM(CASE WHEN reaction_type = 'LIKE' THEN total_count ELSE 0 END),
       SUM(CASE WHEN reaction_type <> 'LIKE' THEN total_count ELSE 0 END),
       MAX(updated_at)
FROM reaction_counters
WHERE target_type = 'POST'
GROUP BY target_id;

DROP TABLE reaction_counters;
RENAME TABLE reaction_counters_v2 TO reaction_counters;

CREATE TABLE reaction_type_catalogue (
    reaction_type VARCHAR(24) PRIMARY KEY,
    display_name VARCHAR(40) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO reaction_type_catalogue (reaction_type, display_name, active, created_at, updated_at)
VALUES
    ('LIKE', 'Like', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
    ('LOVE', 'Love', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
    ('HAHA', 'Haha', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
    ('WOW', 'Wow', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
    ('SAD', 'Sad', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)),
    ('ANGRY', 'Angry', TRUE, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));

CREATE TABLE reaction_commands (
    id BINARY(16) PRIMARY KEY,
    user_id BINARY(16) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL,
    request_hash CHAR(64) NOT NULL,
    response_json JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    expires_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_reaction_command_user_key (user_id, idempotency_key),
    KEY ix_reaction_command_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE reaction_outbox (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    KEY ix_reaction_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
