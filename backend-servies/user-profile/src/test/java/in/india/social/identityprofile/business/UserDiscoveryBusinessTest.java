package in.india.social.identityprofile.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import in.india.social.identityprofile.domain.UserProfile;
import in.india.social.identityprofile.domain.UserStatus;
import in.india.social.identityprofile.dto.DiscoverableUserResponse;
import in.india.social.identityprofile.repository.UserProfileRepository;

@ExtendWith(MockitoExtension.class)
class UserDiscoveryBusinessTest {
    @Mock
    private UserProfileRepository userProfileRepository;

    @InjectMocks
    private UserDiscoveryBusiness userDiscoveryBusiness;

    @Test
    void discoveryReturnsOnlyPublicFieldsAndExcludesTheCurrentUser() {
        UserProfile profile = new UserProfile();
        profile.setId("other-user");
        profile.setHandle("user-123");
        profile.setDisplayName("Asha Sharma");
        profile.setEmailNormalized("private@example.com");
        when(userProfileRepository.findByStatusAndIdNotOrderByCreatedAtDesc(
                UserStatus.ACTIVE, "current-user", PageRequest.of(0, 20,
                        org.springframework.data.domain.Sort.by(
                                org.springframework.data.domain.Sort.Direction.DESC, "createdAt"))))
                .thenReturn(List.of(profile));

        List<DiscoverableUserResponse> users = userDiscoveryBusiness.discover("current-user", 20);

        assertEquals(List.of(new DiscoverableUserResponse("other-user", "Asha Sharma", "user-123")), users);
        verify(userProfileRepository).findByStatusAndIdNotOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(UserStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("current-user"),
                org.mockito.ArgumentMatchers.any(Pageable.class));
    }

    @Test
    void discoveryBoundsTheRequestedPageSize() {
        when(userProfileRepository.findByStatusAndIdNotOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(UserStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("current-user"),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(List.of());

        userDiscoveryBusiness.discover("current-user", 1000);

        verify(userProfileRepository).findByStatusAndIdNotOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(UserStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("current-user"),
                org.mockito.ArgumentMatchers.argThat(pageable -> pageable.getPageSize() == 100));
    }

    @Test
    void profileLookupReturnsNamesForOnlyActiveMatchingUsers() {
        UserProfile profile = new UserProfile();
        profile.setId("other-user");
        profile.setHandle("user-123");
        profile.setDisplayName("Asha Sharma");
        when(userProfileRepository.findByIdInAndStatus(List.of("other-user"), UserStatus.ACTIVE))
                .thenReturn(List.of(profile));

        List<DiscoverableUserResponse> result =
                userDiscoveryBusiness.publicProfiles(List.of("other-user", "other-user"));

        assertEquals(List.of(new DiscoverableUserResponse("other-user", "Asha Sharma", "user-123")), result);
        verify(userProfileRepository).findByIdInAndStatus(List.of("other-user"), UserStatus.ACTIVE);
    }

    @Test
    void discoveryDoesNotUseGeneratedHandleAsDisplayNameWhenNoneWasSaved() {
        UserProfile profile = new UserProfile();
        profile.setId("other-user");
        profile.setHandle("user-d8703952f71d");
        when(userProfileRepository.findByStatusAndIdNotOrderByCreatedAtDesc(
                org.mockito.ArgumentMatchers.eq(UserStatus.ACTIVE),
                org.mockito.ArgumentMatchers.eq("current-user"),
                org.mockito.ArgumentMatchers.any(Pageable.class)))
                .thenReturn(List.of(profile));

        List<DiscoverableUserResponse> users = userDiscoveryBusiness.discover("current-user", 10);

        assertEquals(List.of(new DiscoverableUserResponse("other-user", null, "user-d8703952f71d")), users);
    }
}
