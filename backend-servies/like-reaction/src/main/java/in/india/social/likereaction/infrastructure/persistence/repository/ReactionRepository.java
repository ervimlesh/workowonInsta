package in.india.social.likereaction.infrastructure.persistence.repository;

import in.india.social.likereaction.controller.response.ReactionResponse;
import in.india.social.likereaction.controller.response.ReactionSummaryResponse;
import in.india.social.likereaction.domain.ReactionType;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ReactionRepository {
    private final JdbcTemplate jdbc;

    public ReactionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public MutationResult setReaction(
            UUID userId,
            UUID postId,
            String externalUserId,
            ReactionType reactionType) {
        int inserted = jdbc.update("""
                INSERT IGNORE INTO reactions
                    (id, user_id, post_id, reaction_type, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                """, UUID.randomUUID().toString(), userId.toString(), postId.toString(), reactionType.name());
        if (inserted == 1) {
            adjustCounter(postId, null, reactionType);
            ReactionResponse response = findUserReaction(userId, postId, externalUserId).orElseThrow();
            return new MutationResult(null, reactionType, response, true);
        }

        ExistingReaction existing = jdbc.query("""
                SELECT reaction_type, created_at, updated_at
                FROM reactions
                WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                FOR UPDATE
                """, rs -> rs.next()
                ? new ExistingReaction(
                        ReactionType.valueOf(rs.getString("reaction_type")),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant())
                : null, userId.toString(), postId.toString());
        if (existing == null) {
            throw new IllegalStateException("Reaction disappeared during mutation.");
        }
        if (existing.reactionType() == reactionType) {
            return new MutationResult(existing.reactionType(), reactionType,
                    new ReactionResponse(postId.toString(), externalUserId, reactionType.name(),
                            existing.createdAt(), existing.updatedAt()), false);
        }
        jdbc.update("""
                UPDATE reactions
                SET reaction_type = ?, updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, reactionType.name(), userId.toString(), postId.toString());
        adjustCounter(postId, existing.reactionType(), reactionType);
        ReactionResponse response = findUserReaction(userId, postId, externalUserId).orElseThrow();
        return new MutationResult(existing.reactionType(), reactionType, response, true);
    }

    public Optional<ReactionType> removeReaction(UUID userId, UUID postId) {
        ExistingReaction existing = jdbc.query("""
                SELECT reaction_type, created_at, updated_at
                FROM reactions
                WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                FOR UPDATE
                """, rs -> rs.next()
                ? new ExistingReaction(
                        ReactionType.valueOf(rs.getString("reaction_type")),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant())
                : null, userId.toString(), postId.toString());
        if (existing == null) {
            return Optional.empty();
        }
        jdbc.update("""
                DELETE FROM reactions
                WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, userId.toString(), postId.toString());
        adjustCounter(postId, existing.reactionType(), null);
        return Optional.of(existing.reactionType());
    }

    public Optional<ReactionResponse> findUserReaction(UUID userId, UUID postId, String externalUserId) {
        return jdbc.query("""
                SELECT reaction_type, created_at, updated_at
                FROM reactions
                WHERE user_id = UUID_TO_BIN(?) AND post_id = UUID_TO_BIN(?)
                """, rs -> rs.next()
                ? Optional.of(new ReactionResponse(
                        postId.toString(),
                        externalUserId,
                        rs.getString("reaction_type"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()))
                : Optional.empty(), userId.toString(), postId.toString());
    }

    public ReactionSummaryResponse findSummary(UUID postId) {
        Long[] counters = jdbc.query("""
                SELECT like_count, other_count FROM reaction_counters WHERE post_id = UUID_TO_BIN(?)
                """, rs -> rs.next()
                ? new Long[] {rs.getLong("like_count"), rs.getLong("other_count")}
                : new Long[] {0L, 0L}, postId.toString());
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("""
                SELECT reaction_type, COUNT(*) AS reaction_count
                FROM reactions
                WHERE post_id = UUID_TO_BIN(?)
                GROUP BY reaction_type
                ORDER BY reaction_type
                """, (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                counts.put(rs.getString("reaction_type"), rs.getLong("reaction_count")), postId.toString());
        return new ReactionSummaryResponse(postId.toString(), counters[0], counters[1], counts);
    }

    public List<ReactionCatalogueEntry> activeReactionTypes() {
        return jdbc.query("""
                SELECT reaction_type, display_name
                FROM reaction_type_catalogue
                WHERE active = TRUE
                ORDER BY reaction_type
                """, (rs, row) -> new ReactionCatalogueEntry(
                rs.getString("reaction_type"), rs.getString("display_name")));
    }

    public Optional<CommandRecord> findCommand(UUID userId, String key) {
        return jdbc.query("""
                SELECT request_hash, response_json
                FROM reaction_commands
                WHERE user_id = UUID_TO_BIN(?) AND idempotency_key = ?
                  AND expires_at > UTC_TIMESTAMP(3)
                """, rs -> rs.next()
                ? Optional.of(new CommandRecord(rs.getString("request_hash"), rs.getString("response_json")))
                : Optional.empty(), userId.toString(), key);
    }

    public void storeCommand(UUID userId, String key, String requestHash, String resultJson) {
        jdbc.update("""
                INSERT INTO reaction_commands
                    (id, user_id, idempotency_key, request_hash, response_json, created_at, expires_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, UTC_TIMESTAMP(3),
                        DATE_ADD(UTC_TIMESTAMP(3), INTERVAL 24 HOUR))
                """, UUID.randomUUID().toString(), userId.toString(), key, requestHash, resultJson);
    }

    public void recordEvent(UUID eventId, UUID postId, String eventType, String payload) {
        jdbc.update("""
                INSERT INTO reaction_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(3))
                """, eventId.toString(), postId.toString(), eventType, payload);
    }

    public List<OutboxEvent> pendingOutbox(int limit) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id, event_type, payload
                FROM reaction_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """, (rs, row) -> new OutboxEvent(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"),
                rs.getString("payload")), limit);
    }

    public void markPublished(UUID id) {
        jdbc.update("""
                UPDATE reaction_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    public void recordPublishFailure(UUID id) {
        jdbc.update("""
                UPDATE reaction_outbox SET attempt_count = attempt_count + 1
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    public int reconcileCounters() {
        jdbc.update("""
                UPDATE reaction_counters c
                LEFT JOIN (
                    SELECT post_id,
                           SUM(reaction_type = 'LIKE') AS like_count,
                           SUM(reaction_type <> 'LIKE') AS other_count
                    FROM reactions
                    GROUP BY post_id
                ) actual ON actual.post_id = c.post_id
                SET c.like_count = COALESCE(actual.like_count, 0),
                    c.other_count = COALESCE(actual.other_count, 0),
                    c.updated_at = UTC_TIMESTAMP(3),
                    c.version = c.version + 1
                """);
        return jdbc.update("""
                INSERT INTO reaction_counters (post_id, like_count, other_count, updated_at)
                SELECT post_id, SUM(reaction_type = 'LIKE'), SUM(reaction_type <> 'LIKE'), UTC_TIMESTAMP(3)
                FROM reactions
                GROUP BY post_id
                ON DUPLICATE KEY UPDATE like_count = VALUES(like_count),
                    other_count = VALUES(other_count), updated_at = UTC_TIMESTAMP(3), version = version + 1
                """);
    }

    public int cleanupExpired() {
        jdbc.update("""
                DELETE FROM reaction_commands WHERE expires_at <= UTC_TIMESTAMP(3)
                """);
        return jdbc.update("""
                DELETE FROM reaction_outbox
                WHERE published_at IS NOT NULL
                  AND published_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 30 DAY)
                """);
    }

    private void adjustCounter(UUID postId, ReactionType previous, ReactionType next) {
        long likes = (next != null && next.isLike() ? 1 : 0) - (previous != null && previous.isLike() ? 1 : 0);
        long others = (next != null && !next.isLike() ? 1 : 0) - (previous != null && !previous.isLike() ? 1 : 0);
        jdbc.update("""
                INSERT INTO reaction_counters (post_id, like_count, other_count, updated_at)
                VALUES (UUID_TO_BIN(?), GREATEST(0, ?), GREATEST(0, ?), UTC_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE like_count = GREATEST(0, like_count + VALUES(like_count)),
                    other_count = GREATEST(0, other_count + VALUES(other_count)),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                """, postId.toString(), likes, others);
    }

    public record MutationResult(
            ReactionType previous,
            ReactionType current,
            ReactionResponse response,
            boolean changed) {
    }

    public record CommandRecord(String requestHash, String responseJson) {
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
    }

    public record ReactionCatalogueEntry(String reactionType, String displayName) {
    }

    private record ExistingReaction(ReactionType reactionType, Instant createdAt, Instant updatedAt) {
    }
}
