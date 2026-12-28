package in.india.social.contentpost.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import in.india.social.contentpost.domain.PostStatus;
import in.india.social.contentpost.domain.PostVisibility;
import in.india.social.contentpost.dto.PostResponse;
import in.india.social.contentpost.dto.PostWriteRequest;
import in.india.social.contentpost.repository.ContentPostRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class ContentPostBusinessTest {
    private static final String AUTHOR_ID = "507f1f77bcf86cd799439011";
    private static final String POST_ID = "c15d2a7e-3b1a-4a33-9f65-20f7e098f001";
    private static final String TOKEN = "signed-token";

    @Mock
    private ContentPostRepository repository;
    @Mock
    private IdentityProfileClient identityProfileClient;
    @Mock
    private SocialGraphAccessClient socialGraphAccessClient;
    @Mock
    private MediaReadinessClient mediaReadinessClient;
    @Mock
    private ModerationClient moderationClient;

    private ContentPostBusiness business;

    @BeforeEach
    void setUp() {
        business = new ContentPostBusiness(
                repository,
                identityProfileClient,
                socialGraphAccessClient,
                mediaReadinessClient,
                moderationClient,
                new ObjectMapper());
    }

    @Test
    void createStoresAValidatedDraftAndWritesTheOutboxEvent() {
        PostWriteRequest request = request("  Hello #India  ");
        PostResponse expected = post("Hello #India", PostStatus.DRAFT);
        when(repository.createDraft(AUTHOR_ID, request, List.of("india"))).thenReturn(expected);

        PostResponse result = business.createDraft(AUTHOR_ID, request, TOKEN);

        assertEquals(expected, result);
        verify(identityProfileClient).requireActiveUsers(List.of(), TOKEN);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(repository).recordOutbox(eq(POST_ID), eq("PostCreated"), payload.capture());
        assertTrue(payload.getValue().contains("\"caption\":\"Hello #India\""), payload.getValue());
    }

    @Test
    void publishChecksMediaAndModerationBeforeChangingDraftState() {
        PostResponse draft = post("Hello", PostStatus.DRAFT);
        PostResponse published = post("Hello", PostStatus.PUBLISHED);
        when(repository.findOwned(POST_ID, AUTHOR_ID)).thenReturn(Optional.of(draft), Optional.of(published));
        when(repository.mediaIds(POST_ID)).thenReturn(List.of());
        when(repository.publishOwned(POST_ID, AUTHOR_ID)).thenReturn(1);

        PostResponse result = business.publish(AUTHOR_ID, POST_ID, TOKEN);

        assertEquals(published, result);
        verify(mediaReadinessClient).requireReady(List.of(), TOKEN);
        verify(moderationClient).requireApproved(AUTHOR_ID, POST_ID, "Hello", List.of(), TOKEN);
        verify(repository).recordOutbox(eq(POST_ID), eq("PostPublished"), anyString());
    }

    @Test
    void publishDoesNotProceedWhenAttachedMediaIsNotReady() {
        when(repository.findOwned(POST_ID, AUTHOR_ID)).thenReturn(Optional.of(post("Hello", PostStatus.DRAFT)));
        when(repository.mediaIds(POST_ID)).thenReturn(List.of("e5ed6242-bce0-4f36-ae1d-22dcae7f9670"));
        doThrow(new ContentPostException(ContentPostException.Reason.MEDIA_NOT_READY))
                .when(mediaReadinessClient).requireReady(org.mockito.ArgumentMatchers.anyList(), anyString());

        assertThrows(ContentPostException.class, () -> business.publish(AUTHOR_ID, POST_ID, TOKEN));

        verify(moderationClient, never()).requireApproved(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList(), org.mockito.ArgumentMatchers.anyString());
        verify(repository, never()).publishOwned(POST_ID, AUTHOR_ID);
    }

    @Test
    void deleteSoftDeletesOnlyAnOwnedPost() {
        when(repository.findOwned(POST_ID, AUTHOR_ID)).thenReturn(Optional.of(post("Hello", PostStatus.PUBLISHED)));
        when(repository.softDeleteOwned(POST_ID, AUTHOR_ID)).thenReturn(1);

        business.delete(AUTHOR_ID, POST_ID);

        verify(repository).softDeleteOwned(POST_ID, AUTHOR_ID);
        verify(repository).recordOutbox(POST_ID, "PostDeleted",
                "{\"postId\":\"c15d2a7e-3b1a-4a33-9f65-20f7e098f001\",\"authorId\":\"507f1f77bcf86cd799439011\"}");
    }

    @Test
    void followersOnlyContentIsNotReturnedToNonFollowers() {
        when(socialGraphAccessClient.relationship(AUTHOR_ID, TOKEN))
                .thenReturn(new SocialGraphAccessClient.Relationship(false, false, false));
        when(repository.findPublishedByAuthor(AUTHOR_ID, "507f1f77bcf86cd799439012", false, 50))
                .thenReturn(List.of());

        List<PostResponse> result =
                business.postsByAuthor(AUTHOR_ID, "507f1f77bcf86cd799439012", TOKEN, 50);

        assertEquals(List.of(), result);
        verify(repository).findPublishedByAuthor(AUTHOR_ID, "507f1f77bcf86cd799439012", false, 50);
    }

    @Test
    void blockedUsersCannotReadPosts() {
        when(socialGraphAccessClient.relationship(AUTHOR_ID, TOKEN))
                .thenReturn(new SocialGraphAccessClient.Relationship(false, false, true));

        assertThrows(ContentPostException.class,
                () -> business.postsByAuthor(AUTHOR_ID, "507f1f77bcf86cd799439012", TOKEN, 50));
        verify(repository, never()).findPublishedByAuthor(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void invalidCaptionIsRejectedBeforeDatabaseAccess() {
        assertThrows(ContentPostException.class, () -> business.createDraft(AUTHOR_ID, request("  "), TOKEN));
        verify(repository, never()).createDraft(
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyList());
    }

    private static PostWriteRequest request(String caption) {
        return new PostWriteRequest(caption, null, null, null, List.of(), List.of());
    }

    private static PostResponse post(String caption, PostStatus status) {
        return new PostResponse(
                POST_ID,
                AUTHOR_ID,
                caption,
                "TEXT",
                PostVisibility.PUBLIC,
                status,
                null,
                in.india.social.contentpost.domain.CommentsPolicy.EVERYONE,
                List.of(),
                List.of(),
                List.of(),
                null,
                null,
                null,
                null);
    }
}
