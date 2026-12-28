package in.india.social.mediaprocessing.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessedArtifact;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.domain.ProcessingResult;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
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
class ProcessingRepositoryTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("media_processing_db")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void persistsDeduplicatedJobsVariantsAndOutboxEvents() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load()
                .migrate();
        ProcessingRepository repository = new ProcessingRepository(
                new JdbcTemplate(dataSource), JsonMapper.builder().build());
        UUID mediaId = UUID.randomUUID();
        ProcessingJob incoming = new ProcessingJob(
                UUID.randomUUID(), mediaId, "IMAGE", "QUEUED", 0,
                "source", UUID.randomUUID() + "/" + mediaId, "image/png", 100,
                "a".repeat(64), Instant.now(), null, null, null);

        UUID jobId = repository.enqueue(incoming);
        assertEquals(jobId, repository.enqueue(new ProcessingJob(
                UUID.randomUUID(), mediaId, "IMAGE", "QUEUED", 0, "source",
                incoming.sourceKey(), "image/png", 100, "a".repeat(64),
                Instant.now(), null, null, null)));

        ProcessingJob claimed = repository.claimNextJob().orElseThrow();
        assertEquals("PROCESSING", claimed.status());
        assertEquals(1, claimed.attemptCount());
        repository.complete(
                claimed,
                new ProcessingResult(
                        List.of(new ProcessedVariant(
                                "THUMBNAIL_320", Path.of("thumbnail.jpg"),
                                "media/" + mediaId + "/variants/thumbnail.jpg",
                                "image/jpeg", 320, 320, null, null, 2048)),
                        List.of(new ProcessedArtifact(
                                Path.of("thumbnail.jpg"),
                                "media/" + mediaId + "/variants/thumbnail.jpg",
                                "image/jpeg", "THUMBNAIL_320", 2048)),
                        Map.of("format", "jpeg")),
                "renditions");

        assertEquals("COMPLETED", repository.findById(jobId).orElseThrow().status());
        var events = repository.findPendingOutbox(10);
        assertEquals(3, events.size());
        assertTrue(events.stream().anyMatch(event -> "MediaProcessingStarted".equals(event.eventType())));
        assertTrue(events.stream().anyMatch(event -> "MediaReady".equals(event.eventType())));
        assertTrue(events.stream().anyMatch(event -> "MediaScanResult".equals(event.eventType())));
    }
}
