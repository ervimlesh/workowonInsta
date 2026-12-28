package in.india.social.socialgraph.business;

import java.util.List;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.india.social.socialgraph.dto.GraphDtos.Connection;
import in.india.social.socialgraph.dto.GraphDtos.Relationship;
import in.india.social.socialgraph.dto.GraphDtos.Suggestion;
import in.india.social.socialgraph.dto.GraphDtos.Summary;
import in.india.social.socialgraph.repository.SocialGraphRepository;

@Service
public class SocialGraphBusiness {
    private static final Pattern USER_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final SocialGraphRepository repository;

    public SocialGraphBusiness(SocialGraphRepository repository) {
        this.repository = repository;
    }

    public Summary summary(String userId) {
        validateUserId(userId);
        return new Summary(
                userId,
                repository.countFollowers(userId),
                repository.countFollowing(userId),
                repository.countIncomingRequests(userId),
                repository.countOutgoingRequests(userId),
                repository.countBlocked(userId));
    }

    public List<Connection> followers(String userId) {
        validateUserId(userId);
        return repository.findFollowers(userId);
    }

    public List<Connection> following(String userId) {
        validateUserId(userId);
        return repository.findFollowing(userId);
    }

    public List<Connection> incomingRequests(String userId) {
        validateUserId(userId);
        return repository.findIncomingRequests(userId);
    }

    public List<Connection> outgoingRequests(String userId) {
        validateUserId(userId);
        return repository.findOutgoingRequests(userId);
    }

    public List<Connection> blockedUsers(String userId) {
        validateUserId(userId);
        return repository.findBlockedUsers(userId);
    }

    public List<Suggestion> suggestions(String userId, List<String> candidateIds) {
        validateUserId(userId);
        if (candidateIds == null || candidateIds.size() > 100) {
            throw new SocialGraphException(SocialGraphException.Reason.INVALID_SUGGESTION_REQUEST);
        }
        LinkedHashSet<String> uniqueCandidates = new LinkedHashSet<>();
        for (String candidateId : candidateIds) {
            validateUserId(candidateId);
            if (!userId.equals(candidateId)) {
                uniqueCandidates.add(candidateId);
            }
        }
        return repository.findSuggestions(userId, List.copyOf(uniqueCandidates));
    }

    public Relationship relationship(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        return new Relationship(
                targetUserId,
                repository.hasAcceptedFollow(userId, targetUserId),
                repository.hasAcceptedFollow(targetUserId, userId),
                repository.hasPendingFollow(userId, targetUserId),
                repository.hasPendingFollow(targetUserId, userId),
                repository.isBlockedBy(userId, targetUserId),
                repository.isBlockedBy(targetUserId, userId));
    }

    @Transactional
    public void follow(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        ensureNotBlocked(userId, targetUserId);
        repository.follow(userId, targetUserId);
    }

    @Transactional
    public void requestFollow(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        ensureNotBlocked(userId, targetUserId);
        repository.requestFollow(userId, targetUserId);
    }

    @Transactional
    public void acceptRequest(String userId, String requesterUserId) {
        validatePair(userId, requesterUserId);
        ensureNotBlocked(userId, requesterUserId);
        if (repository.acceptRequest(requesterUserId, userId) == 0) {
            throw new SocialGraphException(SocialGraphException.Reason.REQUEST_NOT_FOUND);
        }
    }

    @Transactional
    public void rejectRequest(String userId, String requesterUserId) {
        validatePair(userId, requesterUserId);
        if (repository.rejectRequest(requesterUserId, userId) == 0) {
            throw new SocialGraphException(SocialGraphException.Reason.REQUEST_NOT_FOUND);
        }
    }

    @Transactional
    public void cancelRequest(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        if (repository.cancelRequest(userId, targetUserId) == 0) {
            throw new SocialGraphException(SocialGraphException.Reason.REQUEST_NOT_FOUND);
        }
    }

    @Transactional
    public void unfollow(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        repository.removeFollow(userId, targetUserId);
    }

    @Transactional
    public void removeFollower(String userId, String followerUserId) {
        validatePair(userId, followerUserId);
        repository.removeFollow(followerUserId, userId);
    }

    @Transactional
    public void block(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        repository.block(userId, targetUserId);
    }

    @Transactional
    public void unblock(String userId, String targetUserId) {
        validatePair(userId, targetUserId);
        repository.unblock(userId, targetUserId);
    }

    @Transactional
    public void followBack(String userId, String targetUserId) {
        follow(userId, targetUserId);
    }

    private void ensureNotBlocked(String userId, String targetUserId) {
        if (repository.isBlockedEitherWay(userId, targetUserId)) {
            throw new SocialGraphException(SocialGraphException.Reason.BLOCKED);
        }
    }

    private void validatePair(String userId, String targetUserId) {
        validateUserId(userId);
        validateUserId(targetUserId);
        if (userId.equals(targetUserId)) {
            throw new SocialGraphException(SocialGraphException.Reason.SELF_RELATIONSHIP);
        }
    }

    private void validateUserId(String userId) {
        if (userId == null || !USER_ID_PATTERN.matcher(userId).matches()) {
            throw new SocialGraphException(SocialGraphException.Reason.INVALID_USER_ID);
        }
    }
}
