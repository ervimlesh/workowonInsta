CREATE TABLE saved_posts (
    id BINARY(16) PRIMARY KEY,
    user_id BINARY(16) NOT NULL,
    post_id BINARY(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    UNIQUE KEY uq_saved_post_user_post (user_id, post_id),
    KEY ix_saved_post_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE collections (
    id BINARY(16) PRIMARY KEY,
    user_id BINARY(16) NOT NULL,
    name VARCHAR(120) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT chk_collection_visibility_private CHECK (visibility = 'PRIVATE'),
    KEY ix_collections_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE collection_items (
    collection_id BINARY(16) NOT NULL,
    user_id BINARY(16) NOT NULL,
    post_id BINARY(16) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (collection_id, post_id),
    KEY ix_collection_items_user_post (user_id, post_id),
    KEY ix_collection_items_user_created (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE post_shares (
    id BINARY(16) PRIMARY KEY,
    actor_id BINARY(16) NOT NULL,
    post_id BINARY(16) NOT NULL,
    share_channel VARCHAR(32) NOT NULL,
    recipient_id BINARY(16) NULL,
    created_at DATETIME(6) NOT NULL,
    KEY ix_post_shares_post_created (post_id, created_at),
    KEY ix_post_shares_actor_created (actor_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO saved_posts (id, user_id, post_id, created_at)
SELECT id, user_id, post_id, created_at
FROM saved_items;

INSERT INTO collections (id, user_id, name, visibility, created_at, updated_at)
SELECT id, user_id, name, 'PRIVATE', created_at, updated_at
FROM saved_collections;

INSERT INTO collection_items (collection_id, user_id, post_id, created_at)
SELECT collection_id, user_id, post_id, created_at
FROM saved_items
WHERE collection_id IS NOT NULL;

INSERT INTO post_shares (id, actor_id, post_id, share_channel, recipient_id, created_at)
SELECT id, actor_id, post_id, share_channel, recipient_id, created_at
FROM share_records;
