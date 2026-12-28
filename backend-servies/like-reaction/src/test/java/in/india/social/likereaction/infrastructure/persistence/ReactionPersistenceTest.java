package in.india.social.likereaction.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.india.social.likereaction.domain.ReactionType;
import in.india.social.likereaction.infrastructure.persistence.repository.ReactionRepository;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class ReactionPersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("reaction_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesLegacySchemaAndMaintainsUniqueReactionsAndCounters() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        ReactionRepository repository = new ReactionRepository(jdbc);
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        assertTrue(repository.setReaction(userId, postId, userId.toString(), ReactionType.LIKE).changed());
        assertFalse(repository.setReaction(userId, postId, userId.toString(), ReactionType.LIKE).changed());
        assertEquals(1L, repository.findSummary(postId).likeCount());
        assertEquals(0L, repository.findSummary(postId).otherCount());
        assertEquals(6, jdbc.queryForObject("SELECT COUNT(*) FROM reaction_type_catalogue", Integer.class));
    }
}
