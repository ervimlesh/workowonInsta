package in.india.social.stories.application;

import in.india.social.stories.domain.AudiencePolicy;
import in.india.social.stories.dto.CloseFriendsRequest;
import in.india.social.stories.dto.CreateStoryRequest;
import in.india.social.stories.dto.StoryResponse;
import in.india.social.stories.dto.StoryViewerResponse;
import in.india.social.stories.repository.StoryRepository;
import in.india.social.stories.repository.StoryRepository.Story;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StoriesService {
    private final StoryRepository repository;
    private final MediaReadinessClient mediaClient;
    private final SocialGraphClient socialGraph;
    private final TransactionTemplate transactions;
    private final Clock clock;
    private final Duration storyTtl;
    private final Duration tombstoneRetention;
    private final Duration purgeRetention;

    public StoriesService(
            StoryRepository repository,
            MediaReadinessClient mediaClient,
            SocialGraphClient socialGraph,
            TransactionTemplate transactions,
            Clock clock,
            @Value("${app.story.ttl}") Duration storyTtl,
            @Value("${app.story.tombstone-retention}") Duration tombstoneRetention,
            @Value("${app.story.purge-retention}") Duration purgeRetention) {
        this.repository = repository;
        this.mediaClient = mediaClient;
        this.socialGraph = socialGraph;
        this.transactions = transactions;
        this.clock = clock;
        this.storyTtl = storyTtl;
        this.tombstoneRetention = tombstoneRetention;
        this.purgeRetention = purgeRetention;
        if (storyTtl.isNegative() || storyTtl.isZero() || storyTtl.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("Story TTL must be positive and no longer than 24 hours.");
        }
        if (tombstoneRetention.isNegative() || tombstoneRetention.isZero()
                || purgeRetention.compareTo(tombstoneRetention) <= 0) {
            throw new IllegalArgumentException("Purge retention must exceed positive tombstone retention.");
        }
    }

    public StoryResponse create(UUID ownerId, String bearerToken, CreateStoryRequest request) {
        Set<UUID> recipients = new HashSet<>(request.audienceUserIds() == null ? List.of() : request.audienceUserIds());
        validateAudience(request.audiencePolicy(), recipients, ownerId);
        request.items().forEach(item -> mediaClient.requireReady(item.mediaId(), bearerToken));
        Instant now = clock.instant();
        UUID storyId = UUID.randomUUID();
        transactions.executeWithoutResult(ignored -> {
            repository.insertStory(storyId, ownerId, request.audiencePolicy(), now, now.plus(storyTtl));
            int position = 0;
            for (CreateStoryRequest.StoryItemRequest item : request.items()) {
                repository.insertItem(UUID.randomUUID(), storyId, item.mediaId(), position++, item.caption(), now);
            }
            if (request.audiencePolicy() == AudiencePolicy.CUSTOM) {
                repository.insertCustomAudience(storyId, recipients, now);
            }
            repository.enqueue("StoryPublished", storyId, ownerId, now, null);
        });
        return response(requireStory(storyId));
    }

    public StoryResponse get(UUID storyId, UUID viewerId, String bearerToken) {
        expireDue();
        Story story = requireActive(storyId);
        requireVisible(story, viewerId, bearerToken);
        return response(story);
    }

    public List<StoryResponse> byOwner(UUID ownerId, UUID viewerId, String bearerToken) {
        expireDue();
        List<StoryResponse> results = new ArrayList<>();
        for (Story story : repository.findActiveByOwner(ownerId, clock.instant())) {
            if (isVisible(story, viewerId, bearerToken)) {
                results.add(response(story));
            }
        }
        return results;
    }

    public List<StoryResponse> feed(List<UUID> ownerIds, UUID viewerId, String bearerToken) {
        if (ownerIds.size() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At most 100 owners may be requested.");
        }
        expireDue();
        List<StoryResponse> results = new ArrayList<>();
        for (Story story : repository.findActiveByOwners(new HashSet<>(ownerIds), clock.instant())) {
            if (isVisible(story, viewerId, bearerToken)) {
                results.add(response(story));
            }
        }
        return results;
    }

    public void recordView(UUID storyId, UUID viewerId, String bearerToken) {
        expireDue();
        Story story = requireActive(storyId);
        requireVisible(story, viewerId, bearerToken);
        if (story.ownerId().equals(viewerId)) {
            return;
        }
        Instant now = clock.instant();
        transactions.executeWithoutResult(ignored -> {
            if (repository.insertView(storyId, viewerId, now)) {
                repository.publishViewEvent(storyId, story.ownerId(), viewerId, now);
            }
        });
    }

    public List<StoryViewerResponse> viewers(UUID storyId, UUID callerId) {
        expireDue();
        Story story = requireActive(storyId);
        if (!story.ownerId().equals(callerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the story owner may view the viewer list.");
        }
        return repository.findViewers(storyId);
    }

    public void delete(UUID storyId, UUID callerId) {
        expireDue();
        Story story = requireStory(storyId);
        if (!story.ownerId().equals(callerId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Story not found.");
        }
        if (!"ACTIVE".equals(story.status())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Story is no longer active.");
        }
        Instant now = clock.instant();
        transactions.executeWithoutResult(ignored -> repository.markDeleted(storyId, callerId, now, tombstoneRetention));
    }

    public List<UUID> closeFriends(UUID ownerId) {
        return repository.closeFriends(ownerId);
    }

    public void replaceCloseFriends(UUID ownerId, CloseFriendsRequest request) {
        Set<UUID> members = new HashSet<>(request.memberIds());
        if (members.contains(ownerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The owner cannot be on their own close-friends list.");
        }
        transactions.executeWithoutResult(ignored -> repository.replaceCloseFriends(ownerId, members, clock.instant()));
    }

    public void cleanup() {
        Instant now = clock.instant();
        transactions.executeWithoutResult(ignored -> {
            repository.expireDue(now, 500, tombstoneRetention);
            repository.purgeExpired(now, now.plus(purgeRetention));
        });
    }

    private void expireDue() {
        transactions.executeWithoutResult(ignored -> repository.expireDue(clock.instant(), 500, tombstoneRetention));
    }

    private void validateAudience(AudiencePolicy policy, Set<UUID> recipientIds, UUID ownerId) {
        if (policy == AudiencePolicy.CUSTOM && recipientIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "CUSTOM stories require at least one recipient.");
        }
        if (policy != AudiencePolicy.CUSTOM && !recipientIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Recipients are supported only for CUSTOM stories.");
        }
        if (recipientIds.contains(ownerId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The owner cannot be a custom recipient.");
        }
    }

    private boolean isVisible(Story story, UUID viewerId, String bearerToken) {
        if (story.ownerId().equals(viewerId)) {
            return true;
        }
        SocialGraphClient.Relationship relationship = socialGraph.relationship(story.ownerId(), bearerToken);
        if (relationship.blockedByMe() || relationship.blockedYou()) {
            return false;
        }
        return switch (story.audiencePolicy()) {
            case PUBLIC -> true;
            case FOLLOWERS -> relationship.following();
            case CLOSE_FRIENDS -> repository.isCloseFriend(story.ownerId(), viewerId);
            case CUSTOM -> repository.hasCustomAudience(story.id(), viewerId);
        };
    }

    private void requireVisible(Story story, UUID viewerId, String bearerToken) {
        if (!isVisible(story, viewerId, bearerToken)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Story not found.");
        }
    }

    private Story requireActive(UUID storyId) {
        Story story = requireStory(storyId);
        if (!"ACTIVE".equals(story.status()) || !story.expiresAt().isAfter(clock.instant())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Story is no longer active.");
        }
        return story;
    }

    private Story requireStory(UUID storyId) {
        Story story = repository.find(storyId);
        if (story == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Story not found.");
        }
        return story;
    }

    private StoryResponse response(Story story) {
        return new StoryResponse(
                story.id(),
                story.ownerId(),
                story.audiencePolicy(),
                story.status(),
                story.createdAt(),
                story.expiresAt(),
                repository.findItems(story.id()),
                repository.viewCount(story.id()));
    }
}
