ALTER TABLE follow_edges
    ADD COLUMN follower_id_text VARCHAR(64) NULL,
    ADD COLUMN followee_id_text VARCHAR(64) NULL;

UPDATE follow_edges
SET follower_id_text = LOWER(HEX(follower_id)),
    followee_id_text = LOWER(HEX(followee_id));

ALTER TABLE follow_edges
    DROP INDEX uq_follow,
    DROP INDEX ix_followee_status,
    DROP COLUMN follower_id,
    DROP COLUMN followee_id,
    CHANGE COLUMN follower_id_text follower_id VARCHAR(64) NOT NULL,
    CHANGE COLUMN followee_id_text followee_id VARCHAR(64) NOT NULL,
    ADD UNIQUE KEY uq_follow (follower_id, followee_id),
    ADD KEY ix_followee_status (followee_id, status, created_at);

ALTER TABLE user_blocks
    ADD COLUMN blocker_id_text VARCHAR(64) NULL,
    ADD COLUMN blocked_id_text VARCHAR(64) NULL;

UPDATE user_blocks
SET blocker_id_text = LOWER(HEX(blocker_id)),
    blocked_id_text = LOWER(HEX(blocked_id));

ALTER TABLE user_blocks
    DROP INDEX uq_block,
    DROP COLUMN blocker_id,
    DROP COLUMN blocked_id,
    CHANGE COLUMN blocker_id_text blocker_id VARCHAR(64) NOT NULL,
    CHANGE COLUMN blocked_id_text blocked_id VARCHAR(64) NOT NULL,
    ADD UNIQUE KEY uq_block (blocker_id, blocked_id);

ALTER TABLE user_mutes
    ADD COLUMN muter_id_text VARCHAR(64) NULL,
    ADD COLUMN muted_id_text VARCHAR(64) NULL;

UPDATE user_mutes
SET muter_id_text = LOWER(HEX(muter_id)),
    muted_id_text = LOWER(HEX(muted_id));

ALTER TABLE user_mutes
    DROP INDEX uq_mute,
    DROP COLUMN muter_id,
    DROP COLUMN muted_id,
    CHANGE COLUMN muter_id_text muter_id VARCHAR(64) NOT NULL,
    CHANGE COLUMN muted_id_text muted_id VARCHAR(64) NOT NULL,
    ADD UNIQUE KEY uq_mute (muter_id, muted_id);
