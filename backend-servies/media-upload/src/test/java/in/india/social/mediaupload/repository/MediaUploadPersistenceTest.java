package in.india.social.mediaupload.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.india.social.mediaupload.repository.MediaUploadRepository.UploadSession;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;
import org.flywaydb.core.Flyway;

@Testcontainers(disabledWithoutDocker = true)
class MediaUploadPersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("media_upload_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesAndPersistsUploadSessionAssetAndTransactionalEvents() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();
        MediaUploadRepository repository = new MediaUploadRepository(
                new JdbcTemplate(dataSource), JsonMapper.builder().build());
        UUID uploadId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UploadSession session = new UploadSession(
                uploadId,
                mediaId,
                ownerId,
                "private-media",
                ownerId + "/" + mediaId,
                null,
                "image/png",
                1024,
                "a".repeat(64),
                "SIMPLE",
                "INITIATED",
                Instant.now().plusSeconds(600));

        repository.createSession(session);
        repository.completeSession(session);

        var saved = repository.findOwnedMedia(mediaId, ownerId).orElseThrow();
        assertEquals("SCANNING", saved.status());
        assertEquals("PENDING", saved.scanStatus());
        assertEquals("QUARANTINED", saved.lifecycleStatus());
        var eventTypes = repository.findPendingOutbox(10).stream()
                .map(MediaUploadRepository.OutboxEvent::eventType)
                .toList();
        assertEquals(2, eventTypes.size());
        assertTrue(eventTypes.contains("MediaUploadInitiated"));
        assertTrue(eventTypes.contains("MediaUploadCompleted"));
    }
}
