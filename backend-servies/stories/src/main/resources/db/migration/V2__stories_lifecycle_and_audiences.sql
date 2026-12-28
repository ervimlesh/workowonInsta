ALTER TABLE stories
    ADD COLUMN audience_policy VARCHAR(24) NOT NULL DEFAULT 'PUBLIC',
    ADD COLUMN deleted_at DATETIME(6) NULL,
    ADD COLUMN tombstone_until DATETIME(6) NULL;

CREATE TABLE story_audience (
    story_id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (story_id, user_id),
    KEY ix_story_audience_user (user_id, story_id),
    CONSTRAINT fk_story_audience_story FOREIGN KEY (story_id) REFERENCES stories(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_close_friends (
    owner_id BINARY(16) NOT NULL,
    member_id BINARY(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (owner_id, member_id),
    KEY ix_close_friend_member (member_id, owner_id),
    CONSTRAINT chk_close_friend_not_self CHECK (owner_id <> member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_tombstones (
    story_id BINARY(16) PRIMARY KEY,
    owner_id BINARY(16) NOT NULL,
    terminal_status VARCHAR(24) NOT NULL,
    terminal_at DATETIME(6) NOT NULL,
    purge_after DATETIME(6) NOT NULL,
    KEY ix_tombstone_purge (purge_after)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE story_outbox (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    event_id BINARY(16) NOT NULL,
    aggregate_id BINARY(16) NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    payload JSON NOT NULL,
    created_at DATETIME(6) NOT NULL,
    published_at DATETIME(6) NULL,
    UNIQUE KEY uq_outbox_event (event_id),
    KEY ix_outbox_pending (published_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
