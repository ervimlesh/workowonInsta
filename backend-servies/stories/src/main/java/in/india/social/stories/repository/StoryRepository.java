package in.india.social.stories.repository;

import in.india.social.stories.domain.AudiencePolicy;
import in.india.social.stories.dto.StoryResponse;
import in.india.social.stories.dto.StoryViewerResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StoryRepository {
    private final JdbcTemplate jdbc;

    public StoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insertStory(UUID id, UUID ownerId, AudiencePolicy policy, Instant createdAt, Instant expiresAt) {
        jdbc.update("""
                INSERT INTO stories (id, owner_id, visibility, status, expires_at, created_at, audience_policy)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, 'ACTIVE', ?, ?, ?)
                """, id.toString(), ownerId.toString(), policy.name(), createdAt, createdAt, policy.name());
    }

    public void insertItem(UUID itemId, UUID storyId, UUID mediaId, int position, String caption, Instant now) {
        jdbc.update("""
                INSERT INTO story_items (id, story_id, media_id, position_no, caption, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?)
                """, itemId.toString(), storyId.toString(), mediaId.toString(), position, caption, now);
    }

    public void insertCustomAudience(UUID storyId, Collection<UUID> userIds, Instant now) {
        for (UUID userId : userIds) {
            jdbc.update("""
                    INSERT INTO story_audience (story_id, user_id, created_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?)
                    """, storyId.toString(), userId.toString(), now);
        }
    }

    public Story find(UUID storyId) {
        List<Story> stories = jdbc.query("""
                SELECT BIN_TO_UUID(id) story_id, BIN_TO_UUID(owner_id) owner_id,
                       audience_policy, status, created_at, expires_at
                FROM stories WHERE id = UUID_TO_BIN(?)
                """, (rs, row) -> new Story(
                UUID.fromString(rs.getString("story_id")),
                UUID.fromString(rs.getString("owner_id")),
                AudiencePolicy.valueOf(rs.getString("audience_policy")),
                rs.getString("status"),
                instant(rs, "created_at"),
                instant(rs, "expires_at")), storyId.toString());
        return stories.isEmpty() ? null : stories.getFirst();
    }

    public List<Story> findActiveByOwner(UUID ownerId, Instant now) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) story_id, BIN_TO_UUID(owner_id) owner_id,
                       audience_policy, status, created_at, expires_at
                FROM stories
                WHERE owner_id = UUID_TO_BIN(?) AND status = 'ACTIVE' AND expires_at > ?
                ORDER BY created_at DESC
                """, StoryRepository::story, ownerId.toString(), now);
    }

    public List<Story> findActiveByOwners(Collection<UUID> ownerIds, Instant now) {
        if (ownerIds.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", java.util.Collections.nCopies(ownerIds.size(), "UUID_TO_BIN(?)"));
        List<Object> args = new ArrayList<>(ownerIds.stream().map(UUID::toString).toList());
        args.add(now);
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) story_id, BIN_TO_UUID(owner_id) owner_id,
                       audience_policy, status, created_at, expires_at
                FROM stories
                WHERE owner_id IN (%s) AND status = 'ACTIVE' AND expires_at > ?
                ORDER BY created_at DESC
                """.formatted(placeholders), StoryRepository::story, args.toArray());
    }

    public List<StoryResponse.StoryItemResponse> findItems(UUID storyId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) item_id, BIN_TO_UUID(media_id) media_id, position_no, caption
                FROM story_items WHERE story_id = UUID_TO_BIN(?) ORDER BY position_no
                """, (rs, row) -> new StoryResponse.StoryItemResponse(
                UUID.fromString(rs.getString("item_id")),
                UUID.fromString(rs.getString("media_id")),
                rs.getInt("position_no"),
                rs.getString("caption")), storyId.toString());
    }

    public long viewCount(UUID storyId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM story_views WHERE story_id = UUID_TO_BIN(?)", Long.class, storyId.toString());
        return count == null ? 0 : count;
    }

    public boolean hasCustomAudience(UUID storyId, UUID viewerId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM story_audience
                WHERE story_id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                """, Integer.class, storyId.toString(), viewerId.toString());
        return count != null && count > 0;
    }

    public boolean isCloseFriend(UUID ownerId, UUID viewerId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM story_close_friends
                WHERE owner_id = UUID_TO_BIN(?) AND member_id = UUID_TO_BIN(?)
                """, Integer.class, ownerId.toString(), viewerId.toString());
        return count != null && count > 0;
    }

    public List<UUID> closeFriends(UUID ownerId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(member_id) FROM story_close_friends
                WHERE owner_id = UUID_TO_BIN(?) ORDER BY created_at
                """, (rs, row) -> UUID.fromString(rs.getString(1)), ownerId.toString());
    }

    public void replaceCloseFriends(UUID ownerId, Set<UUID> memberIds, Instant now) {
        jdbc.update("DELETE FROM story_close_friends WHERE owner_id = UUID_TO_BIN(?)", ownerId.toString());
        for (UUID memberId : memberIds) {
            jdbc.update("""
                    INSERT INTO story_close_friends (owner_id, member_id, created_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?)
                    """, ownerId.toString(), memberId.toString(), now);
        }
    }

    public boolean insertView(UUID storyId, UUID viewerId, Instant now) {
        return jdbc.update("""
                INSERT IGNORE INTO story_views (id, story_id, viewer_id, viewed_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?)
                """, UUID.randomUUID().toString(), storyId.toString(), viewerId.toString(), now) == 1;
    }

    public List<StoryViewerResponse> findViewers(UUID storyId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(viewer_id) viewer_id, viewed_at
                FROM story_views WHERE story_id = UUID_TO_BIN(?) ORDER BY viewed_at DESC
                """, (rs, row) -> new StoryViewerResponse(
                UUID.fromString(rs.getString("viewer_id")), instant(rs, "viewed_at")), storyId.toString());
    }

    public List<Story> expireDue(Instant now, int limit, java.time.Duration tombstoneRetention) {
        List<Story> due = jdbc.query("""
                SELECT BIN_TO_UUID(id) story_id, BIN_TO_UUID(owner_id) owner_id,
                       audience_policy, status, created_at, expires_at
                FROM stories WHERE status = 'ACTIVE' AND expires_at <= ?
                ORDER BY expires_at LIMIT ?
                """, StoryRepository::story, now, limit);
        for (Story story : due) {
            if (jdbc.update("""
                    UPDATE stories SET status = 'EXPIRED', tombstone_until = ?
                    WHERE id = UUID_TO_BIN(?) AND status = 'ACTIVE' AND expires_at <= ?
                    """, now.plus(tombstoneRetention), story.id().toString(), now) == 1) {
                enqueue("StoryExpired", story.id(), story.ownerId(), now, null);
            }
        }
        return due;
    }

    public boolean markDeleted(UUID storyId, UUID ownerId, Instant now, java.time.Duration tombstoneRetention) {
        int updated = jdbc.update("""
                UPDATE stories SET status = 'DELETED', deleted_at = ?, tombstone_until = ?
                WHERE id = UUID_TO_BIN(?) AND owner_id = UUID_TO_BIN(?) AND status = 'ACTIVE'
                """, now, now.plus(tombstoneRetention), storyId.toString(), ownerId.toString());
        if (updated == 1) {
            enqueue("StoryDeleted", storyId, ownerId, now, null);
            return true;
        }
        return false;
    }

    public void enqueue(String type, UUID storyId, UUID ownerId, Instant occurredAt, UUID viewerId) {
        UUID eventId = UUID.randomUUID();
        String payload = viewerId == null
                ? "{\"eventId\":\"%s\",\"eventType\":\"%s\",\"storyId\":\"%s\",\"ownerId\":\"%s\",\"occurredAt\":\"%s\"}"
                    .formatted(eventId, type, storyId, ownerId, occurredAt)
                : "{\"eventId\":\"%s\",\"eventType\":\"%s\",\"storyId\":\"%s\",\"ownerId\":\"%s\",\"viewerId\":\"%s\",\"occurredAt\":\"%s\"}"
                    .formatted(eventId, type, storyId, ownerId, viewerId, occurredAt);
        jdbc.update("""
                INSERT INTO story_outbox (event_id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, CAST(? AS JSON), ?)
                """, eventId.toString(), storyId.toString(), type, payload, occurredAt);
    }

    public void publishViewEvent(UUID storyId, UUID ownerId, UUID viewerId, Instant now) {
        enqueue("StoryViewed", storyId, ownerId, now, viewerId);
    }

    public List<OutboxEvent> pendingEvents(int limit) {
        return jdbc.query("""
                SELECT id, BIN_TO_UUID(aggregate_id) aggregate_id, event_type, CAST(payload AS CHAR) payload
                FROM story_outbox WHERE published_at IS NULL ORDER BY id LIMIT ?
                """, (rs, row) -> new OutboxEvent(
                rs.getLong("id"),
                UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"),
                rs.getString("payload")), limit);
    }

    public void markPublished(long id, Instant now) {
        jdbc.update("UPDATE story_outbox SET published_at = ? WHERE id = ? AND published_at IS NULL", now, id);
    }

    public int purgeExpired(Instant now, Instant purgeBefore) {
        List<Story> expired = jdbc.query("""
                SELECT BIN_TO_UUID(id) story_id, BIN_TO_UUID(owner_id) owner_id,
                       audience_policy, status, created_at, expires_at
                FROM stories WHERE status IN ('EXPIRED', 'DELETED') AND tombstone_until <= ?
                LIMIT 500
                """, StoryRepository::story, now);
        for (Story story : expired) {
            jdbc.update("""
                    INSERT INTO story_tombstones (story_id, owner_id, terminal_status, terminal_at, purge_after)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?)
                    ON DUPLICATE KEY UPDATE terminal_status = VALUES(terminal_status), terminal_at = VALUES(terminal_at),
                                            purge_after = VALUES(purge_after)
                    """, story.id().toString(), story.ownerId().toString(), story.status(), now, purgeBefore);
            jdbc.update("DELETE FROM stories WHERE id = UUID_TO_BIN(?)", story.id().toString());
        }
        jdbc.update("DELETE FROM story_tombstones WHERE purge_after <= ?", now);
        return expired.size();
    }

    public record Story(UUID id, UUID ownerId, AudiencePolicy audiencePolicy, String status, Instant createdAt, Instant expiresAt) {
    }

    public record OutboxEvent(long id, UUID aggregateId, String eventType, String payload) {
    }

    private static Story story(ResultSet rs, int row) throws SQLException {
        return new Story(
                UUID.fromString(rs.getString("story_id")),
                UUID.fromString(rs.getString("owner_id")),
                AudiencePolicy.valueOf(rs.getString("audience_policy")),
                rs.getString("status"),
                instant(rs, "created_at"),
                instant(rs, "expires_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        return rs.getTimestamp(column).toInstant();
    }
}
