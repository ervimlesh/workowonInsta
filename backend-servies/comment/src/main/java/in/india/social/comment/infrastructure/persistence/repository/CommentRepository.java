package in.india.social.comment.infrastructure.persistence.repository;

import in.india.social.comment.controller.response.CommentResponse;
import in.india.social.comment.domain.CommentException;
import in.india.social.comment.domain.CommentRules.Mention;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class CommentRepository {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public CommentRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public CommentResponse create(
            UUID postId,
            UUID commentId,
            UUID authorId,
            String externalAuthorId,
            UUID parentId,
            String body,
            String status,
            List<Mention> mentions,
            List<String> externalMentions,
            int maximumDepth) {
        int depth = 0;
        if (parentId != null) {
            Parent parent = jdbc.query("""
                    SELECT BIN_TO_UUID(post_id) AS post_id, status, depth
                    FROM comments
                    WHERE id = UUID_TO_BIN(?)
                    FOR UPDATE
                    """, rs -> rs.next()
                    ? new Parent(
                            UUID.fromString(rs.getString("post_id")),
                            rs.getString("status"),
                            rs.getInt("depth"))
                    : null, parentId.toString());
            if (parent == null || !parent.postId().equals(postId) || !"VISIBLE".equals(parent.status())) {
                throw new CommentException(HttpStatus.NOT_FOUND, "Reply target is not available.");
            }
            depth = parent.depth() + 1;
            if (depth > maximumDepth) {
                throw new CommentException(HttpStatus.BAD_REQUEST, "Maximum comment reply depth exceeded.");
            }
        }
        jdbc.update("""
                INSERT INTO comments
                    (id, post_id, author_id, author_identity_id, parent_comment_id, body, status, reply_count, depth,
                     created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, ?, 0, ?,
                        UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                """, commentId.toString(), postId.toString(), authorId.toString(),
                externalAuthorId, parentId == null ? null : uuidBytes(parentId), body, status, depth);
        if (parentId != null) {
            jdbc.update("""
                    UPDATE comments SET reply_count = reply_count + 1,
                        updated_at = UTC_TIMESTAMP(3), version = version + 1
                    WHERE id = UUID_TO_BIN(?)
                    """, parentId.toString());
        }
        insertMentions(commentId, mentions);
        recordEvent(commentId, "CommentCreated", new EventPayload(
                commentId.toString(), postId.toString(), externalAuthorId, parentId == null ? null : parentId.toString(),
                body, status, externalMentions));
        return toResponse(findById(commentId).orElseThrow(), externalMentions);
    }

    public Optional<CommentRecord> findById(UUID commentId) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(post_id) AS post_id,
                       BIN_TO_UUID(author_id) AS author_id, BIN_TO_UUID(parent_comment_id) AS parent_id,
                       author_identity_id, body, status, depth, reply_count, created_at, updated_at, deleted_at
                FROM comments WHERE id = UUID_TO_BIN(?)
                """, rs -> rs.next()
                ? Optional.of(new CommentRecord(
                        UUID.fromString(rs.getString("id")),
                        UUID.fromString(rs.getString("post_id")),
                        UUID.fromString(rs.getString("author_id")),
                        rs.getString("author_identity_id"),
                        parseUuid(rs.getString("parent_id")),
                        rs.getString("body"),
                        rs.getString("status"),
                        rs.getInt("depth"),
                        rs.getInt("reply_count"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant(),
                        rs.getTimestamp("deleted_at") == null ? null : rs.getTimestamp("deleted_at").toInstant()))
                : Optional.empty(), commentId.toString());
    }

    public Optional<CommentRecord> findOwned(UUID commentId, UUID authorId) {
        return findById(commentId).filter(comment -> comment.authorId().equals(authorId));
    }

    public CommentResponse edit(
            UUID commentId,
            UUID authorId,
            String body,
            String status,
            List<Mention> mentions,
            List<String> externalMentions) {
        CommentRecord existing = findOwned(commentId, authorId)
                .orElseThrow(() -> new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for editing."));
        int updated = jdbc.update("""
                UPDATE comments
                SET body = ?, status = ?, deleted_at = NULL,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND author_id = UUID_TO_BIN(?) AND deleted_at IS NULL
                """, body, status, commentId.toString(), authorId.toString());
        if (updated == 0) {
            throw new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for editing.");
        }
        jdbc.update("DELETE FROM comment_mentions WHERE comment_id = UUID_TO_BIN(?)", commentId.toString());
        insertMentions(commentId, mentions);
        recordEvent(commentId, "CommentUpdated", new EventPayload(
                commentId.toString(), existing.postId().toString(), existing.authorIdentityId(),
                existing.parentId() == null ? null : existing.parentId().toString(), body, status, externalMentions));
        return toResponse(findById(commentId).orElseThrow(), externalMentions);
    }

    public void deleteOwned(UUID commentId, UUID authorId) {
        CommentRecord comment = findOwned(commentId, authorId)
                .orElseThrow(() -> new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for deletion."));
        int updated = jdbc.update("""
                UPDATE comments
                SET body = '', status = 'DELETED', deleted_at = UTC_TIMESTAMP(3),
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND author_id = UUID_TO_BIN(?) AND deleted_at IS NULL
                """, commentId.toString(), authorId.toString());
        if (updated == 0) {
            throw new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for deletion.");
        }
        if (comment.parentId() != null) {
            jdbc.update("""
                    UPDATE comments SET reply_count = GREATEST(0, reply_count - 1),
                        updated_at = UTC_TIMESTAMP(3), version = version + 1
                    WHERE id = UUID_TO_BIN(?)
                    """, comment.parentId().toString());
        }
        recordEvent(commentId, "CommentDeleted", new EventPayload(
                commentId.toString(), comment.postId().toString(), comment.authorIdentityId(),
                comment.parentId() == null ? null : comment.parentId().toString(), null, "DELETED", List.of()));
    }

    public CommentPage findPage(UUID postId, Instant beforeCreatedAt, UUID beforeCommentId, int limit) {
        String cursorFilter = beforeCreatedAt == null ? "" : """
                AND (created_at < ? OR (created_at = ? AND id < UUID_TO_BIN(?)))
                """;
        String sql = """
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(post_id) AS post_id,
                       BIN_TO_UUID(author_id) AS author_id, BIN_TO_UUID(parent_comment_id) AS parent_id,
                       author_identity_id, body, status, depth, reply_count, created_at, updated_at, deleted_at
                FROM comments
                WHERE post_id = UUID_TO_BIN(?)
                  AND (status = 'VISIBLE' OR (status = 'DELETED' AND reply_count > 0))
                """ + cursorFilter + " ORDER BY created_at DESC, id DESC LIMIT ?";
        List<Object> args = new ArrayList<>();
        args.add(postId.toString());
        if (beforeCreatedAt != null) {
            Timestamp timestamp = Timestamp.from(beforeCreatedAt);
            args.add(timestamp);
            args.add(timestamp);
            args.add(beforeCommentId.toString());
        }
        args.add(limit);
        List<CommentRecord> rows = jdbc.query(sql, (rs, row) -> new CommentRecord(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("post_id")),
                UUID.fromString(rs.getString("author_id")),
                rs.getString("author_identity_id"),
                parseUuid(rs.getString("parent_id")),
                rs.getString("body"),
                rs.getString("status"),
                rs.getInt("depth"),
                rs.getInt("reply_count"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getTimestamp("deleted_at") == null ? null : rs.getTimestamp("deleted_at").toInstant()),
                args.toArray());
        return new CommentPage(rows, mapMentions(rows));
    }

    public void saveCursor(
            UUID postId,
            UUID userId,
            String tokenHash,
            Instant lastCreatedAt,
            UUID lastCommentId) {
        jdbc.update("""
                INSERT INTO comment_cursors
                    (id, post_id, user_id, cursor_token_hash, last_created_at, last_comment_id, created_at, expires_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UUID_TO_BIN(?),
                        UTC_TIMESTAMP(3), DATE_ADD(UTC_TIMESTAMP(3), INTERVAL 7 DAY))
                """, UUID.randomUUID().toString(), postId.toString(), userId.toString(),
                tokenHash, Timestamp.from(lastCreatedAt), lastCommentId.toString());
    }

    public Optional<CommentCursor> findCursor(UUID postId, UUID userId, String tokenHash) {
        return jdbc.query("""
                SELECT last_created_at, BIN_TO_UUID(last_comment_id) AS comment_id
                FROM comment_cursors
                WHERE post_id = UUID_TO_BIN(?) AND user_id = UUID_TO_BIN(?)
                  AND cursor_token_hash = ? AND expires_at > UTC_TIMESTAMP(3)
                ORDER BY created_at DESC LIMIT 1
                """, rs -> rs.next()
                ? Optional.of(new CommentCursor(
                        rs.getTimestamp("last_created_at").toInstant(),
                        UUID.fromString(rs.getString("comment_id"))))
                : Optional.empty(), postId.toString(), userId.toString(), tokenHash);
    }

    public boolean report(
            UUID commentId,
            UUID reporterId,
            String externalReporterId,
            String reason,
            String details) {
        int inserted = jdbc.update("""
                INSERT IGNORE INTO comment_reports
                    (id, comment_id, reporter_id, reason, details, status, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, 'OPEN',
                        UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                """, UUID.randomUUID().toString(), commentId.toString(), reporterId.toString(), reason, details);
        if (inserted == 0) {
            return false;
        }
        recordEvent(commentId, "CommentReported", new ReportPayload(
                commentId.toString(), externalReporterId, reason, details));
        return true;
    }

    public void moderate(UUID commentId, String status, String reason) {
        int updated = jdbc.update("""
                UPDATE comments SET status = ?,
                    body = CASE WHEN ? = 'REMOVED' THEN '' ELSE body END,
                    deleted_at = CASE WHEN ? = 'REMOVED' THEN UTC_TIMESTAMP(3) ELSE NULL END,
                    updated_at = UTC_TIMESTAMP(3), version = version + 1
                WHERE id = UUID_TO_BIN(?) AND status <> 'DELETED'
                """, status, status, status, commentId.toString());
        if (updated == 0) {
            throw new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for moderation.");
        }
        recordEvent(commentId, "CommentModerated", new ModerationPayload(commentId.toString(), status, reason));
    }

    public int cleanupExpiredCursors() {
        return jdbc.update("DELETE FROM comment_cursors WHERE expires_at <= UTC_TIMESTAMP(3)");
    }

    public int cleanupPublishedOutbox() {
        return jdbc.update("""
                DELETE FROM comment_outbox
                WHERE published_at IS NOT NULL
                  AND published_at < DATE_SUB(UTC_TIMESTAMP(3), INTERVAL 30 DAY)
                """);
    }

    public List<OutboxEvent> pendingOutbox(int limit) {
        return jdbc.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id, event_type, payload
                FROM comment_outbox
                WHERE published_at IS NULL
                ORDER BY created_at LIMIT ?
                """, (rs, row) -> new OutboxEvent(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"),
                rs.getString("payload")), limit);
    }

    public void markPublished(UUID id) {
        jdbc.update("""
                UPDATE comment_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    public void recordPublishFailure(UUID id) {
        jdbc.update("""
                UPDATE comment_outbox SET attempt_count = attempt_count + 1
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, id.toString());
    }

    private void insertMentions(UUID commentId, List<Mention> mentions) {
        for (Mention mention : mentions) {
            UUID mentionedUser;
            try {
                mentionedUser = in.india.social.comment.security.CommentUserIds.fromIdentityId(mention.userId());
            } catch (IllegalArgumentException exception) {
                throw new CommentException(HttpStatus.BAD_REQUEST, "Comment mention is invalid.", exception);
            }
            jdbc.update("""
                    INSERT IGNORE INTO comment_mentions
                        (id, comment_id, mentioned_user_id, mentioned_identity_id, start_offset, end_offset)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?)
                    """, UUID.randomUUID().toString(), commentId.toString(), mentionedUser.toString(), mention.userId(),
                    mention.startOffset(), mention.endOffset());
        }
    }

    private Map<UUID, List<String>> mapMentions(List<CommentRecord> comments) {
        if (comments.isEmpty()) {
            return Map.of();
        }
        String placeholders = comments.stream().map(ignored -> "UUID_TO_BIN(?)")
                .collect(java.util.stream.Collectors.joining(", "));
        List<Object> args = comments.stream().map(comment -> (Object) comment.id().toString()).toList();
        Map<UUID, List<String>> mentions = new LinkedHashMap<>();
        jdbc.query("""
                SELECT BIN_TO_UUID(comment_id) AS comment_id, mentioned_identity_id AS user_id
                FROM comment_mentions
                WHERE comment_id IN (%s)
                ORDER BY start_offset
                """.formatted(placeholders), (org.springframework.jdbc.core.RowCallbackHandler) rs ->
                mentions.computeIfAbsent(UUID.fromString(rs.getString("comment_id")), ignored -> new ArrayList<>())
                        .add(rs.getString("user_id")), args.toArray());
        return mentions;
    }

    public CommentResponse toResponse(CommentRecord record, List<String> mentionIds) {
        boolean deleted = "DELETED".equals(record.status()) || "REMOVED".equals(record.status());
        return new CommentResponse(
                record.id().toString(),
                record.postId().toString(),
                record.authorIdentityId(),
                record.parentId() == null ? null : record.parentId().toString(),
                deleted ? "" : record.body(),
                record.status(),
                record.depth(),
                record.replyCount(),
                deleted ? List.of() : mentionIds,
                record.createdAt(),
                record.updatedAt());
    }

    private void recordEvent(UUID aggregateId, String eventType, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            jdbc.update("""
                    INSERT INTO comment_outbox (id, aggregate_id, event_type, payload, created_at)
                    VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(3))
                    """, UUID.randomUUID().toString(), aggregateId.toString(), eventType, json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Comment event could not be serialized.", exception);
        }
    }

    private byte[] uuidBytes(UUID value) {
        return java.nio.ByteBuffer.allocate(16)
                .putLong(value.getMostSignificantBits())
                .putLong(value.getLeastSignificantBits())
                .array();
    }

    private UUID parseUuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }

    public record CommentRecord(
            UUID id,
            UUID postId,
            UUID authorId,
            String authorIdentityId,
            UUID parentId,
            String body,
            String status,
            int depth,
            int replyCount,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt) {
    }

    public record CommentPage(List<CommentRecord> rows, Map<UUID, List<String>> mentions) {
    }

    public record CommentCursor(Instant createdAt, UUID commentId) {
    }

    public record OutboxEvent(UUID id, UUID aggregateId, String eventType, String payload) {
    }

    private record Parent(UUID postId, String status, int depth) {
    }

    private record EventPayload(
            String commentId,
            String postId,
            String authorId,
            String parentCommentId,
            String body,
            String status,
            List<String> mentions) {
    }

    private record ReportPayload(String commentId, String reporterId, String reason, String details) {
    }

    private record ModerationPayload(String commentId, String status, String reason) {
    }
}
