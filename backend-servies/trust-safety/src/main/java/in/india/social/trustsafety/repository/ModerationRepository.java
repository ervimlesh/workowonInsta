package in.india.social.trustsafety.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ModerationRepository {
    private final JdbcTemplate jdbcTemplate;

    public ModerationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(
            String decisionId,
            String postId,
            String authorId,
            String decision,
            String reason,
            String captionHash) {
        jdbcTemplate.update("""
                INSERT INTO post_moderation_decisions
                    (id, post_id, author_id, decision, reason_code, caption_sha256, decided_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), ?, ?, ?, ?, UTC_TIMESTAMP(6))
                """,
                decisionId, postId, authorId, decision, reason, captionHash);
    }
}
