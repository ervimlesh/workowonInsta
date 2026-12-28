ALTER TABLE posts
    ADD COLUMN author_id_text VARCHAR(64) NULL;

UPDATE posts
SET author_id_text = LOWER(HEX(author_id));

ALTER TABLE posts
    DROP INDEX ix_author_status,
    DROP COLUMN author_id,
    CHANGE COLUMN author_id_text author_id VARCHAR(64) NOT NULL,
    ADD KEY ix_author_status (author_id, status, published_at);
