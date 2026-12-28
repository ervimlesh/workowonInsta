ALTER TABLE ranking_features
    RENAME COLUMN viewer_id TO user_id,
    ADD COLUMN safety_score DECIMAL(12,6) NOT NULL DEFAULT 0,
    ADD COLUMN total_score DECIMAL(12,6) NOT NULL DEFAULT 0,
    ADD COLUMN updated_at DATETIME(3) NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE ranking_features SET updated_at = computed_at;

ALTER TABLE ranking_features
    MODIFY COLUMN computed_at DATETIME(3) NOT NULL,
    MODIFY COLUMN updated_at DATETIME(3) NOT NULL,
    DROP INDEX uq_rank,
    DROP INDEX ix_rank_user,
    ADD UNIQUE KEY uq_ranking_feature (user_id, post_id),
    ADD KEY ix_ranking_user_computed (user_id, computed_at);

ALTER TABLE ranking_feedback
    RENAME COLUMN viewer_id TO user_id,
    RENAME COLUMN created_at TO event_at,
    MODIFY COLUMN feedback_type VARCHAR(30) NOT NULL,
    MODIFY COLUMN event_at DATETIME(3) NOT NULL,
    DROP INDEX ix_feedback_user,
    DROP INDEX ix_feedback_post,
    ADD KEY ix_feedback_user_event (user_id, event_at),
    ADD KEY ix_feedback_post_event (post_id, event_at);

CREATE TABLE ranking_policies (
    id BINARY(16) PRIMARY KEY,
    policy_name VARCHAR(100) NOT NULL,
    version INT NOT NULL,
    policy_json JSON NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uq_ranking_policy_name_version (policy_name, version),
    KEY ix_ranking_policy_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO ranking_policies
    (id, policy_name, version, policy_json, status, created_at, updated_at)
VALUES
    (UUID_TO_BIN(UUID()), 'baseline', 1,
     JSON_OBJECT('weights', JSON_OBJECT(
         'freshness', 0.24,
         'relationship', 0.22,
         'language', 0.10,
         'topic', 0.14,
         'locality', 0.04,
         'quality', 0.12,
         'engagement', 0.14,
         'feedback', 0.08,
         'safetyPenalty', 0.25)),
     'ACTIVE', UTC_TIMESTAMP(3), UTC_TIMESTAMP(3));

CREATE TABLE ranking_experiments (
    id BINARY(16) PRIMARY KEY,
    experiment_key VARCHAR(80) NOT NULL,
    variant_key VARCHAR(80) NOT NULL,
    allocation_percent DECIMAL(5,2) NOT NULL,
    starts_at DATETIME(3) NOT NULL,
    ends_at DATETIME(3) NOT NULL,
    status VARCHAR(20) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    row_version BIGINT NOT NULL DEFAULT 0,
    UNIQUE KEY uq_ranking_experiment_variant (experiment_key, variant_key),
    KEY ix_ranking_experiment_status_start (status, starts_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ranking_processed_events (
    event_id BINARY(16) PRIMARY KEY,
    processed_at DATETIME(3) NOT NULL,
    KEY ix_ranking_processed_at (processed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE ranking_outbox (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    KEY ix_ranking_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
