package in.india.social.identityprofile.repository;

import java.util.Optional;
import java.util.List;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

import in.india.social.identityprofile.domain.UserProfile;
import in.india.social.identityprofile.domain.UserStatus;

public interface UserProfileRepository extends MongoRepository<UserProfile, String> {
    boolean existsByEmailNormalized(String emailNormalized);

    Optional<UserProfile> findByEmailNormalized(String emailNormalized);

    Optional<UserProfile> findByIdAndStatus(String id, UserStatus status);

    List<UserProfile> findByIdInAndStatus(Iterable<String> ids, UserStatus status);

    List<UserProfile> findByStatusAndIdNotOrderByCreatedAtDesc(
            UserStatus status,
            String excludedUserId,
            Pageable pageable);
}
