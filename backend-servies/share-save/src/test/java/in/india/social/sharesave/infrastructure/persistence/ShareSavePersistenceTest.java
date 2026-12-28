package in.india.social.sharesave.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository.SaveResult;
import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class ShareSavePersistenceTest {
    @Container
    private static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("share_save")
            .withUsername("social")
            .withPassword("test-password");

    @Test
    void migratesLegacyRowsAndPersistsNormalizedMembershipAndOutboxAtomically() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration")
                .target(MigrationVersion.fromVersion("1")).load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID legacyUser = UUID.randomUUID();
        UUID legacyPost = UUID.randomUUID();
        UUID legacyCollection = UUID.randomUUID();
        UUID legacyShare = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO saved_collections (id, user_id, name, visibility, created_at, updated_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), 'Legacy', 'PRIVATE', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                """, legacyCollection.toString(), legacyUser.toString());
        jdbc.update("""
                INSERT INTO saved_items (id, user_id, post_id, collection_id, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), UTC_TIMESTAMP(6))
                """, UUID.randomUUID().toString(), legacyUser.toString(), legacyPost.toString(),
                legacyCollection.toString());
        jdbc.update("""
                INSERT INTO share_records (id, actor_id, post_id, share_channel, recipient_id, created_at)
                VALUES (UUID_TO_BIN(?), UUID_TO_BIN(?), UUID_TO_BIN(?), 'DIRECT', NULL, UTC_TIMESTAMP(6))
                """, legacyShare.toString(), legacyUser.toString(), legacyPost.toString());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

        ShareSaveRepository repository = new ShareSaveRepository(jdbc);
        TransactionTemplate transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        assertTrue(repository.ownsCollection(legacyUser, legacyCollection));
        assertTrue(repository.isSaved(legacyUser, legacyPost));
        assertTrue(repository.hasCollectionItem(legacyUser, legacyCollection, legacyPost));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM post_shares", Integer.class));

        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID collectionId = UUID.randomUUID();
        UUID secondCollectionId = UUID.randomUUID();
        UUID linkId = UUID.randomUUID();
        transactions.execute(status -> {
            repository.createCollection(userId, collectionId, "Reading list");
            repository.createCollection(userId, secondCollectionId, "Later");
            SaveResult saved = repository.save(userId, postId, collectionId);
            assertTrue(saved.savedPostCreated());
            assertTrue(saved.collectionItemCreated());
            SaveResult repeated = repository.save(userId, postId, collectionId);
            assertFalse(repeated.savedPostCreated());
            assertFalse(repeated.collectionItemCreated());
            assertTrue(repository.addCollectionItem(userId, secondCollectionId, postId));
            assertFalse(repository.addCollectionItem(userId, secondCollectionId, postId));
            repository.createShareLink(linkId, userId, postId, "a".repeat(64), Instant.now().plusSeconds(600));
            repository.addOutboxEvent(
                    UUID.randomUUID(), postId, "PostSaved", "{\"postId\":\"" + postId + "\"}");
            return null;
        });
        assertTrue(repository.ownsCollection(userId, collectionId));
        assertEquals(1, repository.savedItems(userId, collectionId, 10, 0).size());
        assertEquals(1, repository.savedItems(userId, null, 10, 0).size());
        assertTrue(repository.activeShareLink("a".repeat(64)).isPresent());
        assertEquals(1, repository.pendingOutbox(10).size());
        assertEquals("PRIVATE", jdbc.queryForObject(
                "SELECT visibility FROM collections WHERE id = UUID_TO_BIN(?)",
                String.class, collectionId.toString()));
        assertEquals("a".repeat(64), jdbc.queryForObject(
                "SELECT token_hash FROM share_links WHERE id = UUID_TO_BIN(?)",
                String.class, linkId.toString()));

        assertTrue(repository.removeCollectionItem(userId, secondCollectionId, postId));
        assertFalse(repository.hasCollectionItem(userId, secondCollectionId, postId));
        assertTrue(repository.isSaved(userId, postId));

        UUID rolledBackPost = UUID.randomUUID();
        transactions.execute(status -> {
            repository.save(userId, rolledBackPost, null);
            repository.addOutboxEvent(UUID.randomUUID(), rolledBackPost, "PostSaved", "{}");
            status.setRollbackOnly();
            return null;
        });
        assertFalse(repository.isSaved(userId, rolledBackPost));
        assertEquals(1, repository.pendingOutbox(10).size());
    }
}
