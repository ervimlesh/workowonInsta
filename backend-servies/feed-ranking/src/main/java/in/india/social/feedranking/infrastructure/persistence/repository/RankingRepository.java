package in.india.social.feedranking.infrastructure.persistence.repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RankingRepository {
    private final JdbcTemplate jdbcTemplate;

    public RankingRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public PolicyRow activePolicy() {
        return jdbcTemplate.query("""
                SELECT policy_name, version, policy_json
                FROM ranking_policies
                WHERE status = 'ACTIVE'
                ORDER BY version DESC
                LIMIT 1
                """, rs -> {
            if (!rs.next()) {
                throw new IllegalStateException("No active ranking policy is configured.");
            }
            return new PolicyRow(rs.getString("policy_name"), rs.getInt("version"), rs.getString("policy_json"));
        });
    }

    public List<ExperimentRow> activeExperiments(Instant now) {
        return jdbcTemplate.query("""
                SELECT experiment_key, variant_key, allocation_percent
                FROM ranking_experiments
                WHERE status = 'ACTIVE' AND starts_at <= ? AND ends_at > ?
                ORDER BY experiment_key, variant_key
                """, (rs, row) -> new ExperimentRow(
                rs.getString("experiment_key"),
                rs.getString("variant_key"),
                rs.getBigDecimal("allocation_percent")),
                Timestamp.from(now), Timestamp.from(now));
    }

    public void saveScore(
            UUID userId,
            UUID postId,
            double affinity,
            double freshness,
            double engagement,
            double quality,
            double safetyPenalty,
            double total,
            String policyVersion) {
        jdbcTemplate.update("""
                INSERT INTO ranking_features
                    (id, user_id, post_id, affinity_score, freshness_score, engagement_score, quality_score,
                     safety_score, total_score, model_version, computed_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, ?, ?, ?, ?, UTC_TIMESTAMP(3), UTC_TIMESTAMP(3))
                ON DUPLICATE KEY UPDATE affinity_score = VALUES(affinity_score),
                    freshness_score = VALUES(freshness_score), engagement_score = VALUES(engagement_score),
                    quality_score = VALUES(quality_score), safety_score = VALUES(safety_score),
                    total_score = VALUES(total_score), model_version = VALUES(model_version),
                    computed_at = UTC_TIMESTAMP(3), updated_at = UTC_TIMESTAMP(3), version = version + 1
                """, UUID.randomUUID().toString(), userId.toString(), postId.toString(),
                affinity, freshness, engagement, quality, safetyPenalty, total, policyVersion);
    }

    public void recordFeedback(UUID userId, UUID postId, String feedbackType, Instant eventAt) {
        jdbcTemplate.update("""
                INSERT INTO ranking_feedback (id, user_id, post_id, feedback_type, event_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?)
                """, UUID.randomUUID().toString(), userId.toString(), postId.toString(),
                feedbackType, Timestamp.from(eventAt));
    }

    public boolean beginEvent(UUID eventId) {
        return jdbcTemplate.update("""
                INSERT IGNORE INTO ranking_processed_events (event_id, processed_at)
                VALUES (UUID_TO_BIN(?), UTC_TIMESTAMP(3))
                """, eventId.toString()) == 1;
    }

    public void enqueueDecision(UUID eventId, UUID userId, String payload) {
        jdbcTemplate.update("""
                INSERT INTO ranking_outbox (id, aggregate_id, event_type, payload, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'RankingDecisionLogged', ?, UTC_TIMESTAMP(3))
                """, eventId.toString(), userId.toString(), payload);
    }

    public List<OutboxRow> pendingOutbox(int limit) {
        return jdbcTemplate.query("""
                SELECT BIN_TO_UUID(id) AS id, BIN_TO_UUID(aggregate_id) AS aggregate_id,
                       event_type, payload
                FROM ranking_outbox
                WHERE published_at IS NULL
                ORDER BY created_at
                LIMIT ?
                """, (rs, row) -> new OutboxRow(
                UUID.fromString(rs.getString("id")),
                UUID.fromString(rs.getString("aggregate_id")),
                rs.getString("event_type"),
                rs.getString("payload")), limit);
    }

    public void markOutboxPublished(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE ranking_outbox SET published_at = UTC_TIMESTAMP(3)
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    public void incrementOutboxAttempts(UUID eventId) {
        jdbcTemplate.update("""
                UPDATE ranking_outbox SET attempt_count = attempt_count + 1
                WHERE id = UUID_TO_BIN(?) AND published_at IS NULL
                """, eventId.toString());
    }

    public record PolicyRow(String name, int version, String policyJson) {
    }

    public record ExperimentRow(String experimentKey, String variantKey, java.math.BigDecimal allocationPercent) {
    }

    public record OutboxRow(UUID id, UUID aggregateId, String eventType, String payload) {
    }
}
