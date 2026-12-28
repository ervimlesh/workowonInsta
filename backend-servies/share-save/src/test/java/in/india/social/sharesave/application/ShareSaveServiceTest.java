package in.india.social.sharesave.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.sharesave.application.port.PostVisibilityPort;
import in.india.social.sharesave.application.port.PostVisibilityPort.VisiblePost;
import in.india.social.sharesave.domain.ShareSaveException;
import in.india.social.sharesave.domain.ShareTokenCodec;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository.SavedItemRecord;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository.SaveResult;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

class ShareSaveServiceTest {
    private ShareSaveRepository repository;
    private PostVisibilityPort content;
    private ShareTokenCodec tokens;
    private ShareSaveService service;

    @BeforeEach
    void setUp() {
        repository = org.mockito.Mockito.mock(ShareSaveRepository.class);
        content = org.mockito.Mockito.mock(PostVisibilityPort.class);
        tokens = new ShareTokenCodec();
        service = new ShareSaveService(repository, content, tokens, JsonMapper.builder().build(),
                Duration.ofDays(7), Duration.ofDays(30), "https://social.example");
    }

    @Test
    void refusesToSavePostsThatAreNotVisibleAndPublished() {
        UUID actor = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        when(content.requireVisiblePublishedPost(post, "caller-token"))
                .thenThrow(new ShareSaveException(HttpStatus.NOT_FOUND, "Post unavailable"));

        assertThrows(ShareSaveException.class, () -> service.save(actor, post, null, "caller-token"));

        verify(repository, never()).save(any(), any(), any());
    }

    @Test
    void rejectsShareLinkTtlBelowMinimumBeforeStoringTheLink() {
        UUID actor = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        when(content.requireVisiblePublishedPost(post, "caller-token"))
                .thenReturn(new VisiblePost(post.toString(), UUID.randomUUID().toString(), "PUBLISHED"));

        ShareSaveException error = assertThrows(ShareSaveException.class,
                () -> service.createShareLink(actor, post, 299L, "caller-token"));

        assertEquals(HttpStatus.BAD_REQUEST, error.status());
        verify(repository, never()).createShareLink(any(), any(), any(), any(), any());
    }

    @Test
    void returnsPlaintextLinkSecretButPersistsOnlyItsDigest() {
        UUID actor = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        when(content.requireVisiblePublishedPost(post, "caller-token"))
                .thenReturn(new VisiblePost(post.toString(), UUID.randomUUID().toString(), "PUBLISHED"));

        ShareSaveService.ShareLinkResponse created = service.createShareLink(actor, post, 3600L, "caller-token");
        String token = created.url().substring(created.url().lastIndexOf('/') + 1);
        org.mockito.ArgumentCaptor<String> hash = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(repository).createShareLink(any(), eq(actor), eq(post), hash.capture(), any());

        assertTrue(created.url().startsWith("https://social.example/api/v1/share-save/links/"));
        assertEquals(64, hash.getValue().length());
        assertEquals(tokens.hash(token), hash.getValue());
        assertTrue(!hash.getValue().equals(token));
    }

    @Test
    void emitsContractEventNamesForSavingAndSharing() {
        UUID actor = UUID.randomUUID();
        UUID post = UUID.randomUUID();
        UUID collection = UUID.randomUUID();
        when(content.requireVisiblePublishedPost(post, "caller-token"))
                .thenReturn(new VisiblePost(post.toString(), UUID.randomUUID().toString(), "PUBLISHED"));
        when(repository.save(actor, post, collection)).thenReturn(new SaveResult(true, true));
        when(repository.findSavedItem(actor, post))
                .thenReturn(Optional.of(new SavedItemRecord(post, collection, Instant.now())));

        service.save(actor, post, collection, "caller-token");
        service.shareInternally(actor, post, "direct", null, "caller-token");

        org.mockito.ArgumentCaptor<String> eventTypes = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(repository, org.mockito.Mockito.times(3))
                .addOutboxEvent(any(), eq(post), eventTypes.capture(), any());
        assertEquals(List.of("PostSaved", "CollectionItemAdded", "PostShared"), eventTypes.getAllValues());
    }
}
