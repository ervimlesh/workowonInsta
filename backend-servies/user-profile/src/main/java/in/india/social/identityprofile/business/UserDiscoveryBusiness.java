package in.india.social.identityprofile.business;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import in.india.social.identityprofile.domain.UserStatus;
import in.india.social.identityprofile.dto.DiscoverableUserResponse;
import in.india.social.identityprofile.repository.UserProfileRepository;
import in.india.social.identityprofile.domain.UserProfile;
import in.india.social.identityprofile.business.PublicUserNotFoundException;

@Service
public class UserDiscoveryBusiness {
    private static final int MAX_RESULTS = 100;

    private final UserProfileRepository userProfileRepository;

    public UserDiscoveryBusiness(UserProfileRepository userProfileRepository) {
        this.userProfileRepository = userProfileRepository;
    }

    public List<DiscoverableUserResponse> discover(String currentUserId, int requestedLimit) {
        int limit = Math.max(1, Math.min(requestedLimit, MAX_RESULTS));
        return userProfileRepository.findByStatusAndIdNotOrderByCreatedAtDesc(
                        UserStatus.ACTIVE,
                        currentUserId,
                        PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, "createdAt")))
                .stream()
                .map(this::publicProfile)
                .toList();
    }

    public DiscoverableUserResponse publicProfile(String userId) {
        UserProfile user = userProfileRepository.findByIdAndStatus(userId, UserStatus.ACTIVE)
                .orElseThrow(PublicUserNotFoundException::new);
        return publicProfile(user);
    }

    public List<DiscoverableUserResponse> publicProfiles(List<String> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return userProfileRepository.findByIdInAndStatus(userIds.stream().distinct().toList(), UserStatus.ACTIVE)
                .stream()
                .map(this::publicProfile)
                .toList();
    }

    private DiscoverableUserResponse publicProfile(UserProfile user) {
        return new DiscoverableUserResponse(
                user.getId(),
                ProfileNameResolver.displayName(user),
                user.getHandle());
    }
}
