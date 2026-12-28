package in.india.social.contentpost.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import in.india.social.contentpost.domain.CommentsPolicy;
import in.india.social.contentpost.domain.PostStatus;
import in.india.social.contentpost.domain.PostVisibility;
import in.india.social.contentpost.dto.PostMentionRequest;
import in.india.social.contentpost.dto.PostMediaRequest;
import in.india.social.contentpost.dto.PostResponse;
import in.india.social.contentpost.dto.PostWriteRequest;

@Repository
public class ContentPostRepository {
    private static final String POST_COLUMNS = """
            SELECT BIN_TO_UUID(id) AS id, author_id, caption, post_type, visibility, status,
                   location_code, comments_policy, published_at, created_at, updated_at, deleted_at
            FROM posts
            """;

    private final JdbcTemplate jdbcTemplate;

    public ContentPostRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PostResponse createDraft(String authorId, PostWriteRequest request, List<String> hashtags) {
        String postId = UUID.randomUUID().toString();
        PostVisibility visibility = visibility(request);
        CommentsPolicy commentsPolicy = commentsPolicy(request);
        jdbcTemplate.update("""
                INSERT INTO posts (
                    id, author_id, caption, post_type, visibility, status, location_code,
                    comments_policy, comments_enabled, published_at, created_at, updated_at, version
                )
                VALUES (
                    UUID_TO_BIN(?), ?, ?, ?, ?, 'DRAFT', ?,
                    ?, ?, NULL, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 0
                )
                """,
                postId,
                authorId,
                request.caption().trim(),
                postType(request),
                visibility.name(),
                request.locationCode(),
                commentsPolicy.name(),
                commentsPolicy != CommentsPolicy.NONE);
        replaceMetadata(postId, request.media(), request.mentions(), hashtags);
        return findById(postId).orElseThrow(() -> new IllegalStateException("Created draft could not be reloaded."));
    }

    public int updateOwned(String postId, String authorId, PostWriteRequest request, List<String> hashtags) {
        int changed = jdbcTemplate.update("""
                UPDATE posts
                SET caption = ?, post_type = ?, visibility = ?, location_code = ?, comments_policy = ?,
                    comments_enabled = ?, updated_at = UTC_TIMESTAMP(6), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND author_id = ? AND status IN ('DRAFT', 'PUBLISHED')
                """,
                request.caption().trim(),
                postType(request),
                visibility(request).name(),
                request.locationCode(),
                commentsPolicy(request).name(),
                commentsPolicy(request) != CommentsPolicy.NONE,
                postId,
                authorId);
        if (changed > 0) {
            replaceMetadata(postId, request.media(), request.mentions(), hashtags);
        }
        return changed;
    }

    public int publishOwned(String postId, String authorId) {
        return jdbcTemplate.update("""
                UPDATE posts
                SET status = 'PUBLISHED', published_at = UTC_TIMESTAMP(6),
                    updated_at = UTC_TIMESTAMP(6), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND author_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                """, postId, authorId);
    }

    public int softDeleteOwned(String postId, String authorId) {
        return jdbcTemplate.update("""
                UPDATE posts
                SET status = 'DELETED', deleted_at = UTC_TIMESTAMP(6),
                    updated_at = UTC_TIMESTAMP(6), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND author_id = ? AND status <> 'DELETED'
                """, postId, authorId);
    }

    public Optional<PostResponse> findById(String postId) {
        return jdbcTemplate.query(POST_COLUMNS + """
                WHERE id = UUID_TO_BIN(?) AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> mapPost(resultSet), postId)
                .stream()
                .findFirst()
                .map(this::withMetadata);
    }

    public Optional<PostResponse> findVisibleById(
            String postId,
            String viewerId,
            boolean followsAuthor) {
        return jdbcTemplate.query(POST_COLUMNS + """
                WHERE id = UUID_TO_BIN(?) AND status = 'PUBLISHED' AND deleted_at IS NULL
                  AND (visibility = 'PUBLIC'
                    OR (visibility = 'FOLLOWERS' AND (? = TRUE OR author_id = ?))
                    OR (visibility = 'PRIVATE' AND author_id = ?))
                """,
                (resultSet, rowNumber) -> mapPost(resultSet),
                postId, followsAuthor, viewerId, viewerId)
                .stream()
                .findFirst()
                .map(this::withMetadata);
    }

    public List<PostResponse> findPublishedByAuthor(
            String authorId,
            String viewerId,
            boolean followsAuthor,
            int limit) {
        return jdbcTemplate.query(POST_COLUMNS + """
                WHERE author_id = ? AND status = 'PUBLISHED' AND deleted_at IS NULL
                  AND (visibility = 'PUBLIC'
                    OR (visibility = 'FOLLOWERS' AND (? = TRUE OR author_id = ?))
                    OR (visibility = 'PRIVATE' AND author_id = ?))
                ORDER BY published_at DESC, created_at DESC
                LIMIT ?
                """,
                (resultSet, rowNumber) -> mapPost(resultSet),
                authorId, followsAuthor, viewerId, viewerId, limit)
                .stream()
                .map(this::withMetadata)
                .toList();
    }

    public List<PostResponse> findOwnDrafts(String authorId, int limit) {
        return jdbcTemplate.query(POST_COLUMNS + """
                WHERE author_id = ? AND status = 'DRAFT' AND deleted_at IS NULL
                ORDER BY updated_at DESC
                LIMIT ?
                """, (resultSet, rowNumber) -> mapPost(resultSet), authorId, limit)
                .stream()
                .map(this::withMetadata)
                .toList();
    }

    public Optional<PostResponse> findOwned(String postId, String authorId) {
        return jdbcTemplate.query(POST_COLUMNS + """
                WHERE id = UUID_TO_BIN(?) AND author_id = ? AND deleted_at IS NULL
                """, (resultSet, rowNumber) -> mapPost(resultSet), postId, authorId)
                .stream()
                .findFirst()
                .map(this::withMetadata);
    }

    public boolean hasMedia(String postId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_media WHERE post_id = UUID_TO_BIN(?)",
                Integer.class,
                postId);
        return count != null && count > 0;
    }

    public List<String> mediaIds(String postId) {
        return jdbcTemplate.query(
                "SELECT BIN_TO_UUID(media_id) FROM post_media WHERE post_id = UUID_TO_BIN(?) ORDER BY position_no",
                (resultSet, rowNumber) -> resultSet.getString(1),
                postId);
    }

    public void recordOutbox(String postId, String eventType, String payload) {
        jdbcTemplate.update("""
                INSERT INTO post_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, CAST(? AS JSON), UTC_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), postId, eventType, payload);
    }

    public List<OutboxEvent> findPendingOutbox(int limit) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id,
                       event_type, CAST(payload AS CHAR) AS payload
                FROM post_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """,
                (resultSet, rowNumber) -> new OutboxEvent(
                        resultSet.getString("id"),
                        resultSet.getString("aggregate_id"),
                        resultSet.getString("event_type"),
                        resultSet.getString("payload")),
                limit);
    }

    public void markOutboxPublished(String eventId) {
        jdbcTemplate.update("""
                UPDATE post_outbox SET published_at = UTC_TIMESTAMP(6)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId);
    }

    private void replaceMetadata(
            String postId,
            List<PostMediaRequest> media,
            List<PostMentionRequest> mentions,
            List<String> hashtags) {
        jdbcTemplate.update("DELETE FROM post_media WHERE post_id = UUID_TO_BIN(?)", postId);
        jdbcTemplate.update("DELETE FROM post_mentions WHERE post_id = UUID_TO_BIN(?)", postId);
        jdbcTemplate.update("DELETE FROM post_hashtags WHERE post_id = UUID_TO_BIN(?)", postId);

        if (media != null) {
            for (PostMediaRequest item : media) {
                jdbcTemplate.update("""
                        INSERT INTO post_media (id, post_id, media_id, position_no, alt_text, created_at)
                        VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(6))
                        """,
                        UUID.randomUUID().toString(), postId, item.mediaId(), item.sortOrder(), item.altText());
            }
        }
        if (mentions != null) {
            for (PostMentionRequest item : mentions) {
                jdbcTemplate.update("""
                        INSERT INTO post_mentions (
                            id, post_id, mentioned_user_id, start_offset, end_offset
                        )
                        VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?)
                        """,
                        UUID.randomUUID().toString(), postId, item.userId(), item.startOffset(), item.endOffset());
            }
        }
        for (String hashtag : hashtags) {
            jdbcTemplate.update("""
                    INSERT INTO post_hashtags (post_id, hashtag, created_at)
                    VALUES (UUID_TO_BIN(?), ?, UTC_TIMESTAMP(6))
                    """, postId, hashtag);
        }
    }

    private PostResponse withMetadata(PostResponse post) {
        List<PostResponse.Media> media = jdbcTemplate.query("""
                SELECT BIN_TO_UUID(media_id) AS media_id, position_no, alt_text
                FROM post_media WHERE post_id = UUID_TO_BIN(?) ORDER BY position_no
                """,
                (resultSet, rowNumber) -> new PostResponse.Media(
                        resultSet.getString("media_id"),
                        resultSet.getInt("position_no"),
                        resultSet.getString("alt_text")),
                post.id());
        List<PostResponse.Mention> mentions = jdbcTemplate.query("""
                SELECT mentioned_user_id, start_offset, end_offset
                FROM post_mentions WHERE post_id = UUID_TO_BIN(?) ORDER BY start_offset
                """,
                (resultSet, rowNumber) -> new PostResponse.Mention(
                        resultSet.getString("mentioned_user_id"),
                        resultSet.getInt("start_offset"),
                        resultSet.getInt("end_offset")),
                post.id());
        List<String> hashtags = jdbcTemplate.query("""
                SELECT hashtag FROM post_hashtags WHERE post_id = UUID_TO_BIN(?) ORDER BY hashtag
                """,
                (resultSet, rowNumber) -> resultSet.getString("hashtag"),
                post.id());
        return new PostResponse(
                post.id(), post.authorId(), post.caption(), post.postType(), post.visibility(),
                post.status(), post.locationCode(), post.commentsPolicy(), media, mentions, hashtags,
                post.publishedAt(), post.createdAt(), post.updatedAt(), post.deletedAt());
    }

    private PostResponse mapPost(ResultSet resultSet) throws SQLException {
        return new PostResponse(
                resultSet.getString("id"),
                resultSet.getString("author_id"),
                resultSet.getString("caption"),
                resultSet.getString("post_type"),
                PostVisibility.valueOf(resultSet.getString("visibility")),
                PostStatus.valueOf(resultSet.getString("status")),
                resultSet.getString("location_code"),
                CommentsPolicy.valueOf(resultSet.getString("comments_policy")),
                List.of(),
                List.of(),
                List.of(),
                toInstant(resultSet.getTimestamp("published_at")),
                toInstant(resultSet.getTimestamp("created_at")),
                toInstant(resultSet.getTimestamp("updated_at")),
                toInstant(resultSet.getTimestamp("deleted_at")));
    }

    private java.time.Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private PostVisibility visibility(PostWriteRequest request) {
        return request.visibility() == null ? PostVisibility.PUBLIC : request.visibility();
    }

    private CommentsPolicy commentsPolicy(PostWriteRequest request) {
        return request.commentsPolicy() == null ? CommentsPolicy.EVERYONE : request.commentsPolicy();
    }

    private String postType(PostWriteRequest request) {
        int mediaCount = request.media() == null ? 0 : request.media().size();
        return mediaCount == 0 ? "TEXT" : mediaCount == 1 ? "IMAGE" : "CAROUSEL";
    }

    public record OutboxEvent(String id, String aggregateId, String eventType, String payload) {
    }
}
