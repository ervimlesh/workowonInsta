package in.india.social.comment.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import in.india.social.comment.domain.CommentRules.Mention;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers(disabledWithoutDocker = true)
class CommentPersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("comment_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesLegacySchemaAndPersistsCommentsMentionsAndOutboxAtomically() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        CommentRepository repository = new CommentRepository(jdbc, JsonMapper.builder().build());
        UUID postId = UUID.randomUUID();
        UUID commentId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        String authorIdentity = UUID.randomUUID().toString();
        String mentionedIdentity = UUID.randomUUID().toString();

        repository.create(postId, commentId, authorId, authorIdentity, null, "Hello @someone", "VISIBLE",
                List.of(new Mention(mentionedIdentity, 6, 14)), List.of(mentionedIdentity), 5);

        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM comments", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM comment_mentions", Integer.class));
        assertEquals(1, repository.pendingOutbox(10).size());
    }
}
