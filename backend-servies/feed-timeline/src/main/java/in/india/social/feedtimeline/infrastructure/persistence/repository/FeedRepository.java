package in.india.social.feedtimeline.infrastructure.persistence.repository;

import in.india.social.feedtimeline.domain.FeedCandidate;
import in.india.social.feedtimeline.domain.FeedCursor;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FeedRepository {
    private final JdbcTemplate jdbcTemplate;

    public FeedRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean beginEvent(UUID eventId) {
        return jdbcTemplate.update("""
                INSERT IGNORE INTO feed_processed_events (event_id, processed_at)
                VALUES (UUID_TO_BIN(?), UTC_TIMESTAMP(3))
                """, eventId.toString()) == 1;
    }

    public void publishPost(UUID postId, UUID authorId, Instant publishedAt) {
        Timestamp timestamp = Timestamp.from(publishedAt);
        jdbcTemplate.update("""
                INSERT INTO feed_published_posts
                    (post_id, author_id, published_at, deleted_at, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, NULL, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE author_id = VALUES(author_id), published_at = VALUES(published_at),
                    deleted_at = NULL, updated_at = UTC_TIMESTAMP(3), version = version + 1
                """, postId.toString(), authorId.toString(), timestamp);
    }

    public void deletePost(UUID postId) {
        jdbcTemplate.update("""
                UPDATE feed_published_posts
                SET deleted_at = UTC_TIMESTAMP(3), updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE post_id = UUID_TO_BIN(?)
                """, postId.toString());
        jdbcTemplate.update("DELETE FROM feed_entries WHERE post_id = UUID_TO_BIN(?)", postId.toString());
    }

    public long followerCount(UUID authorId) {
        Long count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM feed_follow_edges WHERE followee_user_id = UUID_TO_BIN(?)
                """, Long.class, authorId.toString());
        return count == null ? 0 : count;
    }

    public void fanoutPublishedPost(UUID postId, UUID authorId, Instant publishedAt, int threshold, int ttlDays) {
        Timestamp published = Timestamp.from(publishedAt);
        Timestamp expires = Timestamp.from(publishedAt.plusSeconds(ttlDays * 24L * 60 * 60));
        jdbcTemplate.update("""
                INSERT IGNORE INTO feed_entries
                    (id, recipient_user_id, post_id, author_id, source_type, score, published_at,
                     inserted_at, expires_at, created_at, updated_at)
                SELECT UUID_TO_BIN(UUID()), f.follower_user_id, UUID_TO_BIN(?), UUID_TO_BIN(?),
                       'FOLLOWING', 0, ?, UTC_TIMESTAMP(3), ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)
                FROM feed_follow_edges f
                WHERE f.followee_user_id = UUID_TO_BIN(?)
                  AND (SELECT COUNT(*) FROM feed_follow_edges x
                       WHERE x.followee_user_id = UUID_TO_BIN(?)) < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = f.follower_user_id AND b.blocked_user_id = f.followee_user_id)
                         OR (b.blocker_user_id = f.followee_user_id AND b.blocked_user_id = f.follower_user_id)
                  )
                """, postId.toString(), authorId.toString(), published, expires,
                authorId.toString(), authorId.toString(), threshold);
    }

    public void createFollow(UUID followerId, UUID followeeId, int threshold, int ttlDays) {
        jdbcTemplate.update("""
                INSERT INTO feed_follow_edges
                    (follower_user_id, followee_user_id, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE updated_at = UTC_TIMESTAMP(3), version = version + 1
                """, followerId.toString(), followeeId.toString());
        jdbcTemplate.update("""
                INSERT IGNORE INTO feed_entries
                    (id, recipient_user_id, post_id, author_id, source_type, score, published_at,
                     inserted_at, expires_at, created_at, updated_at)
                SELECT UUID_TO_BIN(UUID()), UUID_TO_BIN(?), p.post_id, p.author_id,
                       'FOLLOWING', 0, p.published_at, UTC_TIMESTAMP(3),
                       DATE_ADD(p.published_at, INTERVAL ? DAY), UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)
                FROM feed_published_posts p
                WHERE p.author_id = UUID_TO_BIN(?)
                  AND p.deleted_at IS NULL
                  AND p.published_at >= DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                  AND (SELECT COUNT(*) FROM feed_follow_edges x
                       WHERE x.followee_user_id = UUID_TO_BIN(?)) < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = UUID_TO_BIN(?) AND b.blocked_user_id = p.author_id)
                         OR (b.blocker_user_id = p.author_id AND b.blocked_user_id = UUID_TO_BIN(?))
                  )
                """, followerId.toString(), ttlDays, followeeId.toString(), ttlDays, followeeId.toString(),
                threshold, followerId.toString(), followerId.toString());
    }

    public void removeFollow(UUID followerId, UUID followeeId) {
        jdbcTemplate.update("""
                DELETE FROM feed_follow_edges
                WHERE follower_user_id = UUID_TO_BIN(?) AND followee_user_id = UUID_TO_BIN(?)
                """, followerId.toString(), followeeId.toString());
        jdbcTemplate.update("""
                DELETE FROM feed_entries
                WHERE recipient_user_id = UUID_TO_BIN(?) AND author_id = UUID_TO_BIN(?)
                """, followerId.toString(), followeeId.toString());
    }

    public void block(UUID blockerId, UUID blockedId) {
        jdbcTemplate.update("""
                INSERT IGNORE INTO feed_blocks (blocker_user_id, blocked_user_id, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UTC_TIMESTAMP(3))
                """, blockerId.toString(), blockedId.toString());
        jdbcTemplate.update("""
                DELETE FROM feed_follow_edges
                WHERE (follower_user_id = UUID_TO_BIN(?) AND followee_user_id = UUID_TO_BIN(?))
                   OR (follower_user_id = UUID_TO_BIN(?) AND followee_user_id = UUID_TO_BIN(?))
                """, blockerId.toString(), blockedId.toString(), blockedId.toString(), blockerId.toString());
        jdbcTemplate.update("""
                DELETE FROM feed_entries
                WHERE (recipient_user_id = UUID_TO_BIN(?) AND author_id = UUID_TO_BIN(?))
                   OR (recipient_user_id = UUID_TO_BIN(?) AND author_id = UUID_TO_BIN(?))
                """, blockerId.toString(), blockedId.toString(), blockedId.toString(), blockerId.toString());
    }

    public void unblock(UUID blockerId, UUID blockedId) {
        jdbcTemplate.update("""
                DELETE FROM feed_blocks
                WHERE blocker_user_id = UUID_TO_BIN(?) AND blocked_user_id = UUID_TO_BIN(?)
                """, blockerId.toString(), blockedId.toString());
    }

    public void updatePrivacy(UUID userId, boolean privateAccount) {
        jdbcTemplate.update("""
                INSERT INTO feed_user_privacy (user_id, private_account, updated_at)
                VALUES (UUID_TO_BIN(?), ?, UTC_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE private_account = VALUES(private_account),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                """, userId.toString(), privateAccount);
        if (privateAccount) {
            jdbcTemplate.update("""
                    DELETE e FROM feed_entries e
                    WHERE e.author_id = UUID_TO_BIN(?)
                      AND NOT EXISTS (
                          SELECT 1 FROM feed_follow_edges f
                          WHERE f.follower_user_id = e.recipient_user_id
                            AND f.followee_user_id = e.author_id
                      )
                    """, userId.toString());
        }
    }

    public List<FeedCandidate> findFanoutCandidates(UUID recipientId, FeedCursor cursor, int limit) {
        String cursorSql = cursor == null ? "" : """
                AND (e.published_at < ? OR (e.published_at = ? AND e.post_id < UUID_TO_BIN(?)))
                """;
        String sql = """
                SELECT BIN_TO_UUID(e.post_id) AS post_id, BIN_TO_UUID(e.author_id) AS author_id,
                       e.published_at, e.score
                FROM feed_entries e
                JOIN feed_published_posts p ON p.post_id = e.post_id
                WHERE e.recipient_user_id = UUID_TO_BIN(?)
                  AND (e.expires_at IS NULL OR e.expires_at > UTC_TIMESTAMP(3))
                  AND p.deleted_at IS NULL
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = e.recipient_user_id AND b.blocked_user_id = e.author_id)
                         OR (b.blocker_user_id = e.author_id AND b.blocked_user_id = e.recipient_user_id)
                  )
                """ + cursorSql + " ORDER BY e.published_at DESC, e.post_id DESC LIMIT ?";
        return queryCandidates(sql, recipientId, cursor, limit);
    }

    public List<FeedCandidate> findHighFollowerCandidates(UUID recipientId, FeedCursor cursor, int threshold, int ttlDays, int limit) {
        String cursorSql = cursor == null ? "" : """
                AND (p.published_at < ? OR (p.published_at = ? AND p.post_id < UUID_TO_BIN(?)))
                """;
        String sql = """
                SELECT BIN_TO_UUID(p.post_id) AS post_id, BIN_TO_UUID(p.author_id) AS author_id,
                       p.published_at, 0 AS score
                FROM feed_published_posts p
                JOIN feed_follow_edges f ON f.followee_user_id = p.author_id
                WHERE f.follower_user_id = UUID_TO_BIN(?)
                  AND p.deleted_at IS NULL
                  AND p.published_at >= DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                  AND (SELECT COUNT(*) FROM feed_follow_edges x
                       WHERE x.followee_user_id = p.author_id) >= ?
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_entries e
                      WHERE e.recipient_user_id = f.follower_user_id AND e.post_id = p.post_id
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = f.follower_user_id AND b.blocked_user_id = p.author_id)
                         OR (b.blocker_user_id = p.author_id AND b.blocked_user_id = f.follower_user_id)
                  )
                """ + cursorSql + " ORDER BY p.published_at DESC, p.post_id DESC LIMIT ?";
        List<Object> parameters = new java.util.ArrayList<>();
        parameters.add(recipientId.toString());
        parameters.add(ttlDays);
        parameters.add(threshold);
        addCursorParameters(parameters, cursor);
        parameters.add(limit);
        return jdbcTemplate.query(sql, (rs, row) -> new FeedCandidate(
                UUID.fromString(rs.getString("post_id")),
                UUID.fromString(rs.getString("author_id")),
                rs.getTimestamp("published_at").toInstant(),
                rs.getDouble("score")), parameters.toArray());
    }

    public List<FeedCandidate> findDiscoveryCandidates(
            UUID recipientId,
            List<UUID> authorIds,
            FeedCursor cursor,
            int ttlDays,
            int limit) {
        if (authorIds.isEmpty()) {
            return List.of();
        }
        String placeholders = authorIds.stream().map(ignored -> "UUID_TO_BIN(?)")
                .collect(java.util.stream.Collectors.joining(", "));
        String cursorSql = cursor == null ? "" : """
                AND (p.published_at < ? OR (p.published_at = ? AND p.post_id < UUID_TO_BIN(?)))
                """;
        String sql = """
                SELECT BIN_TO_UUID(p.post_id) AS post_id, BIN_TO_UUID(p.author_id) AS author_id,
                       p.published_at, 0.2 AS score
                FROM feed_published_posts p
                WHERE p.author_id IN (%s)
                  AND p.deleted_at IS NULL
                  AND p.published_at >= DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_follow_edges f
                      WHERE f.follower_user_id = UUID_TO_BIN(?) AND f.followee_user_id = p.author_id
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_user_privacy privacy
                      WHERE privacy.user_id = p.author_id AND privacy.private_account = TRUE
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = UUID_TO_BIN(?) AND b.blocked_user_id = p.author_id)
                         OR (b.blocker_user_id = p.author_id AND b.blocked_user_id = UUID_TO_BIN(?))
                  )
                """.formatted(placeholders) + cursorSql
                + " ORDER BY p.published_at DESC, p.post_id DESC LIMIT ?";
        List<Object> parameters = new java.util.ArrayList<>();
        authorIds.forEach(id -> parameters.add(id.toString()));
        parameters.add(ttlDays);
        parameters.add(recipientId.toString());
        parameters.add(recipientId.toString());
        parameters.add(recipientId.toString());
        addCursorParameters(parameters, cursor);
        parameters.add(limit);
        return jdbcTemplate.query(sql, (rs, row) -> new FeedCandidate(
                UUID.fromString(rs.getString("post_id")),
                UUID.fromString(rs.getString("author_id")),
                rs.getTimestamp("published_at").toInstant(),
                rs.getDouble("score")), parameters.toArray());
    }

    public void recordCursor(UUID userId, String tokenHash, FeedCursor cursor) {
        Timestamp lastSeenAt = Timestamp.from(cursor.publishedAt());
        int updated = jdbcTemplate.update("""
                UPDATE feed_cursors
                SET last_seen_at = ?, last_post_id = UUID_TO_BIN(?),
                    expires_at = DATE_ADD(UTC_TIMESTAMP(3), INTERVAL 7 DAY),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE user_id = UUID_TO_BIN(?) AND cursor_token_hash = ?
                """, lastSeenAt, cursor.postId().toString(), userId.toString(), tokenHash);
        if (updated == 0) {
            jdbcTemplate.update("""
                    INSERT INTO feed_cursors
                        (id, user_id, cursor_token_hash, last_post_id, last_seen_at, expires_at, created_at, updated_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, UUID_TO_BIN(?), ?, DATE_ADD(UTC_TIMESTAMP(3), INTERVAL 7 DAY),
                            UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                    """, UUID.randomUUID().toString(), userId.toString(), tokenHash,
                    cursor.postId().toString(), lastSeenAt);
        }
    }

    public java.util.Optional<FeedCursor> findCursor(UUID userId, String tokenHash) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(last_post_id) AS post_id, last_seen_at
                FROM feed_cursors
                WHERE user_id = UUID_TO_BIN(?) AND cursor_token_hash = ?
                  AND expires_at > UTC_TIMESTAMP(3)
                ORDER BY created_at DESC
                LIMIT 1
                """, rs -> rs.next()
                ? java.util.Optional.of(new FeedCursor(
                        rs.getTimestamp("last_seen_at").toInstant(),
                        UUID.fromString(rs.getString("post_id"))))
                : java.util.Optional.empty(), userId.toString(), tokenHash);
    }

    public void enqueueImpression(UUID userId, UUID eventId, String payload) {
        jdbcTemplate.update("""
                INSERT INTO feed_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'FeedImpression', ?, UTC_TIMESTAMP(3))
                """, eventId.toString(), userId.toString(), payload);
    }

    public List<OutboxEvent> findPendingOutbox(int limit) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id,
                       event_type, payload
                FROM feed_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """, (rs, row) -> new OutboxEvent(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"),
                rs.getString("payload")), limit);
    }

    public void markOutboxPublished(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE feed_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    public void incrementOutboxAttempts(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE feed_outbox SET attempt_count = attempt_count + 1
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    public void rebuild(UUID userId, int threshold, int ttlDays) {
        jdbcTemplate.update("DELETE FROM feed_entries WHERE recipient_user_id = UUID_TO_BIN(?)", userId.toString());
        jdbcTemplate.update("""
                INSERT IGNORE INTO feed_entries
                    (id, recipient_user_id, post_id, author_id, source_type, score, published_at,
                     inserted_at, expires_at, created_at, updated_at)
                SELECT UUID_TO_BIN(UUID()), UUID_TO_BIN(?), p.post_id, p.author_id, 'FOLLOWING', 0,
                       p.published_at, UTC_TIMESTAMP(3), DATE_ADD(p.published_at, INTERVAL ? DAY),
                       UTC_TIMESTAMP(3), UTC_TIMESTAMP(3)
                FROM feed_published_posts p
                JOIN feed_follow_edges f ON f.followee_user_id = p.author_id
                WHERE f.follower_user_id = UUID_TO_BIN(?)
                  AND p.deleted_at IS NULL
                  AND p.published_at >= DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                  AND (SELECT COUNT(*) FROM feed_follow_edges x
                       WHERE x.followee_user_id = p.author_id) < ?
                  AND NOT EXISTS (
                      SELECT 1 FROM feed_blocks b
                      WHERE (b.blocker_user_id = UUID_TO_BIN(?) AND b.blocked_user_id = p.author_id)
                         OR (b.blocker_user_id = p.author_id AND b.blocked_user_id = UUID_TO_BIN(?))
                  )
                """, userId.toString(), ttlDays, userId.toString(), ttlDays, threshold,
                userId.toString(), userId.toString());
    }

    public int cleanupExpired(int retentionDays) {
        int removedEntries = jdbcTemplate.update("""
                DELETE FROM feed_entries
                WHERE (expires_at IS NOT NULL AND expires_at <= UTC_TIMESTAMP(3))
                   OR post_id IN (
                       SELECT post_id FROM feed_published_posts
                       WHERE deleted_at IS NOT NULL
                          OR published_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                   )
                """, retentionDays);
        int removedPosts = jdbcTemplate.update("""
                DELETE FROM feed_published_posts
                WHERE deleted_at IS NOT NULL
                   OR published_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL ? DAY)
                """, retentionDays);
        jdbcTemplate.update("DELETE FROM feed_cursors WHERE expires_at <= UTC_TIMESTAMP(3)");
        jdbcTemplate.update("""
                DELETE FROM feed_processed_events
                WHERE processed_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 30 DAY)
                """);
        jdbcTemplate.update("""
                DELETE FROM feed_outbox
                WHERE published_at IS NOT NULL
                  AND published_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 30 DAY)
                """);
        return removedEntries + removedPosts;
    }

    private List<FeedCandidate> queryCandidates(String sql, UUID recipientId, FeedCursor cursor, int limit) {
        List<Object> parameters = new java.util.ArrayList<>();
        parameters.add(recipientId.toString());
        addCursorParameters(parameters, cursor);
        parameters.add(limit);
        return jdbcTemplate.query(sql, (rs, row) -> new FeedCandidate(
                UUID.fromString(rs.getString("post_id")),
                UUID.fromString(rs.getString("author_id")),
                rs.getTimestamp("published_at").toInstant(),
                rs.getDouble("score")), parameters.toArray());
    }

    private void addCursorParameters(List<Object> parameters, FeedCursor cursor) {
        if (cursor != null) {
            Timestamp timestamp = Timestamp.from(cursor.publishedAt());
            parameters.add(timestamp);
            parameters.add(timestamp);
            parameters.add(cursor.postId().toString());
        }
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
    }
}
