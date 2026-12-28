package in.india.social.feedranking.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository;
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
class RankingPersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("ranking_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesPoliciesAndPersistsFeatureScoresAndOutbox() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        RankingRepository repository = new RankingRepository(jdbc);
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();

        assertEquals("baseline", repository.activePolicy().name());
        repository.saveScore(userId, postId, 0.8, 0.7, 0.6, 0.5, -0.1, 0.75, "baseline:1");
        repository.enqueueDecision(UUID.randomUUID(), userId, "{\"userId\":\"" + userId + "\"}");

        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM ranking_features WHERE user_id = UUID_TO_BIN(?)", Integer.class, userId.toString()));
        assertEquals(1, repository.pendingOutbox(10).size());
        assertEquals(0, repository.activeExperiments(Instant.now()).size());
    }
}
