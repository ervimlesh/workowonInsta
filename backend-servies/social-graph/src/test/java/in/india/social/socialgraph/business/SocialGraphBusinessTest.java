package in.india.social.socialgraph.business;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import in.india.social.socialgraph.dto.GraphDtos.Suggestion;
import in.india.social.socialgraph.repository.SocialGraphRepository;

@ExtendWith(MockitoExtension.class)
class SocialGraphBusinessTest {
    @Mock
    private SocialGraphRepository repository;

    @InjectMocks
    private SocialGraphBusiness business;

    @Test
    void followIsRejectedWhenEitherUserHasBlockedTheOther() {
        when(repository.isBlockedEitherWay("viewer-id", "target-id")).thenReturn(true);

        assertThrows(
                SocialGraphException.class,
                () -> business.follow("viewer-id", "target-id"));
        verify(repository, never()).follow("viewer-id", "target-id");
    }

    @Test
    void usersCannotFollowThemselves() {
        assertThrows(
                SocialGraphException.class,
                () -> business.follow("same-user", "same-user"));
        verify(repository, never()).follow("same-user", "same-user");
    }

    @Test
    void acceptingANonexistentRequestReturnsAnError() {
        when(repository.isBlockedEitherWay("owner-id", "requester-id")).thenReturn(false);
        when(repository.acceptRequest("requester-id", "owner-id")).thenReturn(0);

        assertThrows(
                SocialGraphException.class,
                () -> business.acceptRequest("owner-id", "requester-id"));
    }

    @Test
    void followBackCreatesAnAcceptedFollow() {
        when(repository.isBlockedEitherWay("viewer-id", "follower-id")).thenReturn(false);

        business.followBack("viewer-id", "follower-id");

        verify(repository).follow("viewer-id", "follower-id");
    }

    @Test
    void unfollowRemovesTheAcceptedFollow() {
        business.unfollow("viewer-id", "candidate-id");

        verify(repository).removeFollow("viewer-id", "candidate-id");
    }

    @Test
    void cancellingANonexistentRequestReturnsAnError() {
        when(repository.cancelRequest("viewer-id", "target-id")).thenReturn(0);

        assertThrows(
                SocialGraphException.class,
                () -> business.cancelRequest("viewer-id", "target-id"));
    }

    @Test
    void suggestionsDeduplicateCandidatesAndExcludeTheCurrentUser() {
        when(repository.findSuggestions("viewer-id", List.of("candidate-id")))
                .thenReturn(List.of(new Suggestion("candidate-id", 2)));

        List<Suggestion> suggestions = business.suggestions(
                "viewer-id",
                List.of("candidate-id", "viewer-id", "candidate-id"));

        assertEquals(List.of(new Suggestion("candidate-id", 2)), suggestions);
        verify(repository).findSuggestions("viewer-id", List.of("candidate-id"));
    }

    @Test
    void suggestionsRejectMoreThanOneHundredCandidates() {
        List<String> candidateIds = IntStream.range(0, 101)
                .mapToObj(index -> "candidate-" + index)
                .toList();

        assertThrows(
                SocialGraphException.class,
                () -> business.suggestions("viewer-id", candidateIds));
        verify(repository, never()).findSuggestions(eq("viewer-id"), anyList());
    }
}
