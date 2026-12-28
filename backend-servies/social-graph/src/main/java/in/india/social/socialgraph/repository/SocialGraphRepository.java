package in.india.social.socialgraph.repository;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import in.india.social.socialgraph.dto.GraphDtos.Connection;
import in.india.social.socialgraph.dto.GraphDtos.Suggestion;

@Repository
public class SocialGraphRepository {
    private static final String EDGE_INSERT = """
            INSERT INTO follow_edges (id, follower_id, followee_id, status, created_at, updated_at)
            VALUES (UUID_TO_BIN(?), ?, ?, ?, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
            """;

    private final JdbcTemplate jdbcTemplate;

    public SocialGraphRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void follow(String followerId, String followeeId) {
        jdbcTemplate.update(EDGE_INSERT + """
                ON DUPLICATE KEY UPDATE status = 'ACCEPTED', updated_at = UTC_TIMESTAMP(6)
                """,
                UUID.randomUUID().toString(), followerId, followeeId, "ACCEPTED");
    }

    public void requestFollow(String followerId, String followeeId) {
        jdbcTemplate.update("""
                INSERT IGNORE INTO follow_edges (id, follower_id, followee_id, status, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), ?, ?, 'PENDING', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), followerId, followeeId);
    }

    public int acceptRequest(String requesterId, String followeeId) {
        return jdbcTemplate.update("""
                UPDATE follow_edges
                SET status = 'ACCEPTED', updated_at = UTC_TIMESTAMP(6)
                WHERE follower_id = ? AND followee_id = ? AND status = 'PENDING'
                """, requesterId, followeeId);
    }

    public int rejectRequest(String requesterId, String followeeId) {
        return jdbcTemplate.update("""
                DELETE FROM follow_edges
                WHERE follower_id = ? AND followee_id = ? AND status = 'PENDING'
                """, requesterId, followeeId);
    }

    public int cancelRequest(String requesterId, String followeeId) {
        return jdbcTemplate.update("""
                DELETE FROM follow_edges
                WHERE follower_id = ? AND followee_id = ? AND status = 'PENDING'
                """, requesterId, followeeId);
    }

    public void removeFollow(String followerId, String followeeId) {
        jdbcTemplate.update(
                "DELETE FROM follow_edges WHERE follower_id = ? AND followee_id = ?",
                followerId,
                followeeId);
    }

    public void block(String blockerId, String blockedId) {
        jdbcTemplate.update("""
                INSERT IGNORE INTO user_blocks (id, blocker_id, blocked_id, created_at)
                VALUES (UUID_TO_BIN(?), ?, ?, UTC_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), blockerId, blockedId);
        jdbcTemplate.update("""
                DELETE FROM follow_edges
                WHERE (follower_id = ? AND followee_id = ?)
                   OR (follower_id = ? AND followee_id = ?)
                """, blockerId, blockedId, blockedId, blockerId);
    }

    public void unblock(String blockerId, String blockedId) {
        jdbcTemplate.update(
                "DELETE FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?",
                blockerId,
                blockedId);
    }

    public boolean isBlockedEitherWay(String firstUserId, String secondUserId) {
        return count("""
                SELECT COUNT(*) FROM user_blocks
                WHERE (blocker_id = ? AND blocked_id = ?)
                   OR (blocker_id = ? AND blocked_id = ?)
                """, firstUserId, secondUserId, secondUserId, firstUserId) > 0;
    }

    public boolean isBlockedBy(String blockerId, String blockedId) {
        return count(
                "SELECT COUNT(*) FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?",
                blockerId,
                blockedId) > 0;
    }

    public boolean hasAcceptedFollow(String followerId, String followeeId) {
        return hasFollowStatus(followerId, followeeId, "ACCEPTED");
    }

    public boolean hasPendingFollow(String followerId, String followeeId) {
        return hasFollowStatus(followerId, followeeId, "PENDING");
    }

    public long countFollowers(String userId) {
        return count("SELECT COUNT(*) FROM follow_edges WHERE followee_id = ? AND status = 'ACCEPTED'", userId);
    }

    public long countFollowing(String userId) {
        return count("SELECT COUNT(*) FROM follow_edges WHERE follower_id = ? AND status = 'ACCEPTED'", userId);
    }

    public long countIncomingRequests(String userId) {
        return count("SELECT COUNT(*) FROM follow_edges WHERE followee_id = ? AND status = 'PENDING'", userId);
    }

    public long countOutgoingRequests(String userId) {
        return count("SELECT COUNT(*) FROM follow_edges WHERE follower_id = ? AND status = 'PENDING'", userId);
    }

    public long countBlocked(String userId) {
        return count("SELECT COUNT(*) FROM user_blocks WHERE blocker_id = ?", userId);
    }

    public List<Connection> findFollowers(String userId) {
        return findConnections("""
                SELECT follower_id AS user_id, created_at
                FROM follow_edges
                WHERE followee_id = ? AND status = 'ACCEPTED'
                ORDER BY created_at DESC
                """, userId);
    }

    public List<Connection> findFollowing(String userId) {
        return findConnections("""
                SELECT followee_id AS user_id, created_at
                FROM follow_edges
                WHERE follower_id = ? AND status = 'ACCEPTED'
                ORDER BY created_at DESC
                """, userId);
    }

    public List<Connection> findIncomingRequests(String userId) {
        return findConnections("""
                SELECT follower_id AS user_id, created_at
                FROM follow_edges
                WHERE followee_id = ? AND status = 'PENDING'
                ORDER BY created_at DESC
                """, userId);
    }

    public List<Connection> findOutgoingRequests(String userId) {
        return findConnections("""
                SELECT followee_id AS user_id, created_at
                FROM follow_edges
                WHERE follower_id = ? AND status = 'PENDING'
                ORDER BY created_at DESC
                """, userId);
    }

    public List<Connection> findBlockedUsers(String userId) {
        return findConnections("""
                SELECT blocked_id AS user_id, created_at
                FROM user_blocks
                WHERE blocker_id = ?
                ORDER BY created_at DESC
                """, userId);
    }

    public List<Suggestion> findSuggestions(String userId, List<String> candidateIds) {
        if (candidateIds.isEmpty()) {
            return List.of();
        }

        String candidatesQuery = candidateIds.stream()
                .map(ignored -> "SELECT ? AS user_id")
                .collect(Collectors.joining(" UNION ALL "));
        String sql = """
                WITH candidates AS (%s)
                SELECT candidates.user_id, COUNT(DISTINCT mutual.follower_id) AS mutual_following_count
                FROM candidates
                LEFT JOIN follow_edges viewer_follow
                    ON viewer_follow.follower_id = ? AND viewer_follow.status = 'ACCEPTED'
                LEFT JOIN follow_edges mutual
                    ON mutual.follower_id = viewer_follow.followee_id
                   AND mutual.followee_id = candidates.user_id
                   AND mutual.status = 'ACCEPTED'
                WHERE candidates.user_id <> ?
                  AND NOT EXISTS (
                      SELECT 1 FROM follow_edges existing
                      WHERE existing.follower_id = ?
                        AND existing.followee_id = candidates.user_id
                        AND existing.status IN ('ACCEPTED', 'PENDING')
                  )
                  AND NOT EXISTS (
                      SELECT 1 FROM user_blocks blocked
                      WHERE (blocked.blocker_id = ? AND blocked.blocked_id = candidates.user_id)
                         OR (blocked.blocker_id = candidates.user_id AND blocked.blocked_id = ?)
                  )
                GROUP BY candidates.user_id
                ORDER BY mutual_following_count DESC, candidates.user_id
                """.formatted(candidatesQuery);
        List<Object> parameters = new ArrayList<>(candidateIds);
        parameters.add(userId);
        parameters.add(userId);
        parameters.add(userId);
        parameters.add(userId);
        parameters.add(userId);

        return jdbcTemplate.query(sql, (resultSet, rowNumber) -> new Suggestion(
                resultSet.getString("user_id"),
                resultSet.getLong("mutual_following_count")), parameters.toArray());
    }

    private boolean hasFollowStatus(String followerId, String followeeId, String status) {
        return count("""
                SELECT COUNT(*) FROM follow_edges
                WHERE follower_id = ? AND followee_id = ? AND status = ?
                """, followerId, followeeId, status) > 0;
    }

    private long count(String sql, Object... parameters) {
        Long result = jdbcTemplate.queryForObject(sql, Long.class, parameters);
        return Objects.requireNonNull(result, "Count query returned no result.");
    }

    private List<Connection> findConnections(String sql, String userId) {
        return jdbcTemplate.query(sql, (resultSet, rowNumber) -> {
            Timestamp createdAt = resultSet.getTimestamp("created_at");
            return new Connection(resultSet.getString("user_id"), createdAt.toInstant());
        }, userId);
    }
}
