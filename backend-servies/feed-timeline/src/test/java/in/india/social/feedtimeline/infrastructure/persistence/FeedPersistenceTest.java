package in.india.social.feedtimeline.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import in.india.social.feedtimeline.domain.FeedCursor;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class FeedPersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("feed_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesAndMaterializesFollowedAuthorPosts() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        FeedRepository repository = new FeedRepository(new JdbcTemplate(dataSource));
        UUID recipientId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        Instant publishedAt = Instant.now().minusSeconds(30);

        repository.publishPost(postId, authorId, publishedAt);
        repository.createFollow(recipientId, authorId, 10_000, 90);

        assertEquals(1, repository.findFanoutCandidates(recipientId, null, 10).size());
        assertEquals(postId, repository.findFanoutCandidates(recipientId, null, 10).getFirst().postId());
        String cursorHash = "a".repeat(64);
        FeedCursor cursor = new FeedCursor(publishedAt, postId);
        repository.recordCursor(recipientId, cursorHash, cursor);
        assertEquals(cursor, repository.findCursor(recipientId, cursorHash).orElseThrow());
        assertTrue(repository.findCursor(authorId, cursorHash).isEmpty());
    }
}
