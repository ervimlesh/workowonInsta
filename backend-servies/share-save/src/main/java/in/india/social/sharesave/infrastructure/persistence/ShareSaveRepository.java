package in.india.social.sharesave.infrastructure.persistence;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ShareSaveRepository {
    private final JdbcTemplate jdbc;

    public ShareSaveRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public SaveResult save(UUID userId, UUID postId, UUID collectionId) {
        boolean created = jdbc.update("""
                INSERT IGNORE INTO saved_posts (id, user_id, post_id, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UTC_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), userId.toString(), postId.toString()) == 1;
        boolean membershipCreated = collectionId != null && addCollectionItem(userId, collectionId, postId);
        return new SaveResult(created, membershipCreated);
    }

    public boolean unsave(UUID userId, UUID postId) {
        jdbc.update("""
                DELETE FROM collection_items WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, userId.toString(), postId.toString());
        return jdbc.update("""
                DELETE FROM saved_posts WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, userId.toString(), postId.toString()) == 1;
    }

    public boolean isSaved(UUID userId, UUID postId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM saved_posts WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, Integer.class, userId.toString(), postId.toString());
        return count != null && count > 0;
    }

    public boolean addCollectionItem(UUID userId, UUID collectionId, UUID postId) {
        return jdbc.update("""
                INSERT IGNORE INTO collection_items (collection_id, user_id, post_id, created_at)
                SELECT id, user_id, UUID_TO_BIN(?), UTC_TIMESTAMP(6)
                FROM collections
                WHERE id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                  AND EXISTS (
                      SELECT 1 FROM saved_posts
                      WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                  )
                """, postId.toString(), collectionId.toString(), userId.toString(),
                userId.toString(), postId.toString()) == 1;
    }

    public boolean hasCollectionItem(UUID userId, UUID collectionId, UUID postId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM collection_items
                WHERE user_id = UUID_TO_BIN(?) AND collection_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, Integer.class, userId.toString(), collectionId.toString(), postId.toString());
        return count != null && count > 0;
    }

    public boolean removeCollectionItem(UUID userId, UUID collectionId, UUID postId) {
        return jdbc.update("""
                DELETE FROM collection_items
                WHERE user_id = UUID_TO_BIN(?) AND collection_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, userId.toString(), collectionId.toString(), postId.toString()) == 1;
    }

    public boolean moveSavedItem(UUID userId, UUID postId, UUID collectionId) {
        if (!isSaved(userId, postId)) {
            return false;
        }
        jdbc.update("""
                DELETE FROM collection_items WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, userId.toString(), postId.toString());
        return collectionId == null || addCollectionItem(userId, collectionId, postId)
                || hasCollectionItem(userId, collectionId, postId);
    }

    public Optional<SavedItemRecord> findSavedItem(UUID userId, UUID postId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(s.post_id) AS post_id,
                       (SELECT BIN_TO_UUID(ci.collection_id) FROM collection_items ci
                        WHERE ci.user_id = s.user_id AND ci.post_id = s.post_id
                        ORDER BY ci.created_at LIMIT 1) AS collection_id,
                       s.created_at
                FROM saved_posts s
                WHERE s.user_id = UUID_TO_BIN(?) AND s.post_id = UUID_TO_BIN(?)
                """, rs -> rs.next()
                ? Optional.of(new SavedItemRecord(
                        UUID.fromString(rs.getString("post_id")),
                        rs.getString("collection_id") == null ? null : UUID.fromString(rs.getString("collection_id")),
                        rs.getTimestamp("created_at").toInstant()))
                : Optional.empty(), userId.toString(), postId.toString());
    }

    public boolean ownsCollection(UUID userId, UUID collectionId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM collections
                WHERE id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                """, Integer.class, collectionId.toString(), userId.toString());
        return count != null && count > 0;
    }

    public CollectionRecord createCollection(UUID userId, UUID collectionId, String name) {
        jdbc.update("""
                INSERT INTO collections (id, user_id, name, visibility, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, 'PRIVATE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                """, collectionId.toString(), userId.toString(), name);
        return new CollectionRecord(collectionId, name, "PRIVATE", Instant.now());
    }

    public List<CollectionRecord> collections(UUID userId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, name, visibility, created_at
                FROM collections WHERE user_id = UUID_TO_BIN(?)
                ORDER BY created_at DESC
                """, (rs, row) -> new CollectionRecord(
                UUID.fromString(rs.getString("id")), rs.getString("name"), rs.getString("visibility"),
                rs.getTimestamp("created_at").toInstant()), userId.toString());
    }

    public boolean renameCollection(UUID userId, UUID collectionId, String name) {
        return jdbc.update("""
                UPDATE collections SET name = ?, updated_at = UTC_TIMESTAMP(6)
                WHERE id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                """, name, collectionId.toString(), userId.toString()) == 1;
    }

    public boolean deleteCollection(UUID userId, UUID collectionId) {
        jdbc.update("""
                DELETE FROM collection_items
                WHERE collection_id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                """, collectionId.toString(), userId.toString());
        return jdbc.update("""
                DELETE FROM collections WHERE id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                """, collectionId.toString(), userId.toString()) == 1;
    }

    public List<SavedItemRecord> savedItems(UUID userId, UUID collectionId, int limit, int offset) {
        String sql = collectionId == null ? """
                SELECT BIN_TO_UUID(post_id) AS post_id, NULL AS collection_id, created_at
                FROM saved_posts
                WHERE user_id = UUID_TO_BIN(?)
                ORDER BY created_at DESC LIMIT ? OFFSET ?
                """ : """
                SELECT BIN_TO_UUID(s.post_id) AS post_id, BIN_TO_UUID(ci.collection_id) AS collection_id,
                       s.created_at
                FROM collection_items ci
                JOIN saved_posts s ON s.user_id = ci.user_id AND s.post_id = ci.post_id
                WHERE ci.user_id = UUID_TO_BIN(?) AND ci.collection_id = UUID_TO_BIN(?)
                ORDER BY s.created_at DESC LIMIT ? OFFSET ?
                """;
        if (collectionId == null) {
            return jdbc.query(sql, (rs, row) -> savedItem(rs.getString("post_id"), null, rs.getTimestamp("created_at")),
                    userId.toString(), limit, offset);
        }
        return jdbc.query(sql, (rs, row) -> savedItem(
                rs.getString("post_id"), rs.getString("collection_id"), rs.getTimestamp("created_at")),
                userId.toString(), collectionId.toString(), limit, offset);
    }

    private SavedItemRecord savedItem(String postId, String collectionId, Timestamp createdAt) {
        return new SavedItemRecord(
                UUID.fromString(postId),
                collectionId == null ? null : UUID.fromString(collectionId),
                createdAt.toInstant());
    }

    public UUID createInternalShare(UUID actorId, UUID postId, UUID shareId, String channel, UUID recipientId) {
        jdbc.update("""
                INSERT INTO post_shares (id, actor_id, post_id, share_channel, recipient_id, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, UUID_TO_BIN(?), UTC_TIMESTAMP(6))
                """, shareId.toString(), actorId.toString(), postId.toString(), channel,
                recipientId == null ? null : recipientId.toString());
        return shareId;
    }

    public void createShareLink(UUID id, UUID actorId, UUID postId, String tokenHash, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO share_links (id, actor_id, post_id, token_hash, expires_at, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(3))
                """, id.toString(), actorId.toString(), postId.toString(), tokenHash, Timestamp.from(expiresAt));
    }

    public Optional<ShareLinkRecord> activeShareLink(String tokenHash) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(actor_id) AS actor_id,
                       BIN_TO_UUID(post_id) AS post_id, expires_at
                FROM share_links
                WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > UTC_TIMESTAMP(3)
                """, rs -> rs.next()
                ? Optional.of(new ShareLinkRecord(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("actor_id")),
                        UUID.fromString(rs.getString("post_id")),
                        rs.getTimestamp("expires_at").toInstant()))
                : Optional.empty(), tokenHash);
    }

    public boolean revokeShareLink(UUID actorId, UUID linkId) {
        return jdbc.update("""
                UPDATE share_links SET revoked_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND actor_id = UUID_TO_BIN(?) AND revoked_at IS NULL
                """, linkId.toString(), actorId.toString()) == 1;
    }

    public void addOutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
        jdbc.update("""
                INSERT INTO share_save_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(3))
                """, id.toString(), aggregateId.toString(), eventType, payload);
    }

    public List<OutboxEvent> pendingOutbox(int limit) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id, event_type, payload
                FROM share_save_outbox
                WHERE published_at IS NULL ORDER BY created_at LIMIT ?
                """, (rs, row) -> new OutboxEvent(
                UUID.fromString(rs.getString("id")), UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"), rs.getString("payload")), limit);
    }

    public void markPublished(UUID id) {
        jdbc.update("""
                UPDATE share_save_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    public void recordPublishFailure(UUID id) {
        jdbc.update("""
                UPDATE share_save_outbox SET attempt_count = attempt_count + 1
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    public record SaveResult(boolean savedPostCreated, boolean collectionItemCreated) {
    }

    public record CollectionRecord(UUID id, String name, String visibility, Instant createdAt) {
    }

    public record SavedItemRecord(UUID postId, UUID collectionId, Instant savedAt) {
    }

    public record ShareLinkRecord(UUID id, UUID actorId, UUID postId, Instant expiresAt) {
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
    }
}
