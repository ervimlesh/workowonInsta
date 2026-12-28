ALTER TABLE saved_collections
    MODIFY visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    ADD CONSTRAINT chk_saved_collection_private CHECK (visibility = 'PRIVATE');

UPDATE saved_collections SET visibility = 'PRIVATE';

CREATE TABLE share_links (
    id BINARY(16) PRIMARY KEY,
    actor_id BINARY(16) NOT NULL,
    post_id BINARY(16) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    expires_at DATETIME(3) NOT NULL,
    revoked_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    UNIQUE KEY uq_share_link_token_hash (token_hash),
    KEY ix_share_link_actor_created (actor_id, created_at),
    KEY ix_share_link_expiry (expires_at, revoked_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE share_save_outbox (
    id BINARY(16) PRIMARY KEY,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(80) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(3) NOT NULL,
    published_at DATETIME(3) NULL,
    attempt_count INT NOT NULL DEFAULT 0,
    KEY ix_share_save_outbox_pending (published_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
