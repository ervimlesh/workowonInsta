package in.india.social.feedtimeline.application;

import in.india.social.feedtimeline.controller.response.FeedPageResponse;
import in.india.social.feedtimeline.controller.response.FeedPageResponse.Item;
import in.india.social.feedtimeline.controller.response.FeedPageResponse.Media;
import in.india.social.feedtimeline.domain.FeedCandidate;
import in.india.social.feedtimeline.domain.FeedCursor;
import in.india.social.feedtimeline.domain.FeedCursorCodec;
import in.india.social.feedtimeline.domain.FeedException;
import in.india.social.feedtimeline.infrastructure.cache.FeedPageCache;
import in.india.social.feedtimeline.infrastructure.client.ContentPostClient;
import in.india.social.feedtimeline.infrastructure.client.ContentPostClient.PostView;
import in.india.social.feedtimeline.infrastructure.client.FeedRankingClient;
import in.india.social.feedtimeline.infrastructure.client.FeedRankingClient.Candidate;
import in.india.social.feedtimeline.infrastructure.client.FeedRankingClient.ScoreRequest;
import in.india.social.feedtimeline.infrastructure.client.FeedRankingClient.ScoredCandidate;
import in.india.social.feedtimeline.infrastructure.client.IdentityProfileClient;
import in.india.social.feedtimeline.infrastructure.client.IdentityProfileClient.ProfileView;
import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import in.india.social.feedtimeline.security.FeedUserIds;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class FeedTimelineService {
    private final FeedRepository repository;
    private final FeedPageCache cache;
    private final FeedCursorCodec cursorCodec;
    private final ContentPostClient contentClient;
    private final IdentityProfileClient identityClient;
    private final FeedRankingClient rankingClient;
    private final FeedEventRecorder eventRecorder;
    private final ObjectMapper objectMapper;
    private final int highFollowerThreshold;
    private final int ttlDays;
    private final int maximumPageSize;

    public FeedTimelineService(
            FeedRepository repository,
            FeedPageCache cache,
            FeedCursorCodec cursorCodec,
            ContentPostClient contentClient,
            IdentityProfileClient identityClient,
            FeedRankingClient rankingClient,
            FeedEventRecorder eventRecorder,
            ObjectMapper objectMapper,
            @Value("${app.feed.high-follower-threshold:10000}") int highFollowerThreshold,
            @Value("${app.feed.entry-ttl-days:90}") int ttlDays,
            @Value("${app.feed.max-page-size:100}") int maximumPageSize) {
        this.repository = repository;
        this.cache = cache;
        this.cursorCodec = cursorCodec;
        this.contentClient = contentClient;
        this.identityClient = identityClient;
        this.rankingClient = rankingClient;
        this.eventRecorder = eventRecorder;
        this.objectMapper = objectMapper;
        this.highFollowerThreshold = Math.max(1, highFollowerThreshold);
        this.ttlDays = Math.max(1, ttlDays);
        this.maximumPageSize = Math.max(1, Math.min(maximumPageSize, 100));
    }

    public FeedPageResponse home(String identityId, String cursorToken, int requestedLimit, String bearerToken) {
        UUID userId;
        try {
            userId = FeedUserIds.fromIdentityId(identityId);
        } catch (IllegalArgumentException exception) {
            throw new FeedException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is missing.", exception);
        }
        if (requestedLimit < 1 || requestedLimit > maximumPageSize) {
            throw new FeedException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + maximumPageSize + ".");
        }
        FeedCursor cursor = null;
        if (cursorToken != null) {
            cursorCodec.validate(cursorToken);
            cursor = repository.findCursor(userId, cursorCodec.hash(cursorToken))
                    .orElseThrow(() -> new FeedException(HttpStatus.BAD_REQUEST, "Cursor is invalid or expired."));
        }
        int candidateLimit = Math.min(301, requestedLimit * 3 + 1);
        List<FeedCandidate> candidates = cursor == null
                ? cache.get(userId.toString(), requestedLimit)
                        .orElseGet(() -> loadCandidates(userId, null, candidateLimit, bearerToken))
                : loadCandidates(userId, cursor, candidateLimit, bearerToken);
        if (cursor == null) {
            cache.put(userId.toString(), requestedLimit, candidates);
        }

        List<HydratedCandidate> hydrated = new ArrayList<>();
        FeedCandidate lastExamined = null;
        boolean hasMore = false;
        for (int index = 0; index < candidates.size(); index++) {
            FeedCandidate candidate = candidates.get(index);
            lastExamined = candidate;
            PostView post = fetchVisiblePost(candidate, bearerToken);
            if (post != null && "PUBLISHED".equalsIgnoreCase(post.status())) {
                hydrated.add(new HydratedCandidate(candidate, post));
            }
            if (hydrated.size() == requestedLimit) {
                hasMore = index + 1 < candidates.size() || candidates.size() == candidateLimit;
                break;
            }
            hasMore = candidates.size() == candidateLimit;
        }

        if (hydrated.isEmpty()) {
            String nextCursor = recordNextCursor(userId, hasMore, lastExamined, List.of());
            return new FeedPageResponse(List.of(), nextCursor, hasMore);
        }
        Map<String, ProfileView> profiles = fetchProfiles(hydrated, bearerToken);
        List<HydratedCandidate> visible = hydrated.stream()
                .filter(item -> profiles.containsKey(item.post().authorId()))
                .limit(requestedLimit)
                .toList();
        if (visible.isEmpty()) {
            String nextCursor = recordNextCursor(userId, hasMore, lastExamined, List.of());
            return new FeedPageResponse(List.of(), nextCursor, hasMore);
        }

        List<ScoredCandidate> ranked = rank(identityId, userId, visible, bearerToken);
        Map<String, ScoredCandidate> scores = ranked.stream()
                .collect(Collectors.toMap(ScoredCandidate::postId, score -> score, (first, ignored) -> first));
        List<Item> items = visible.stream()
                .map(item -> toItem(item, profiles.get(item.post().authorId()), scores.get(item.post().id())))
                .sorted(Comparator.comparingDouble(Item::score).reversed()
                        .thenComparing(Item::publishedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(Item::postId))
                .toList();

        String nextCursor = recordNextCursor(
                userId, hasMore, lastExamined, items.stream().map(Item::postId).toList());
        return new FeedPageResponse(items, nextCursor, hasMore);
    }

    private String recordNextCursor(
            UUID userId,
            boolean hasMore,
            FeedCandidate lastExamined,
            List<String> postIds) {
        if (hasMore && lastExamined != null) {
            FeedCursor cursor = new FeedCursor(lastExamined.publishedAt(), lastExamined.postId());
            String nextCursor = cursorCodec.newToken();
            eventRecorder.recordCursorAndImpression(
                    userId, cursorCodec.hash(nextCursor), cursor, postIds);
            return nextCursor;
        }
        eventRecorder.recordImpression(userId, postIds);
        return null;
    }

    public void rebuild(String identityId) {
        UUID userId;
        try {
            userId = FeedUserIds.fromIdentityId(identityId);
        } catch (IllegalArgumentException exception) {
            throw new FeedException(HttpStatus.BAD_REQUEST, "userId is invalid.", exception);
        }
        repository.rebuild(userId, highFollowerThreshold, ttlDays);
    }

    private List<FeedCandidate> loadCandidates(UUID userId, FeedCursor cursor, int limit, String bearerToken) {
        Map<UUID, FeedCandidate> unique = new LinkedHashMap<>();
        repository.findFanoutCandidates(userId, cursor, limit).forEach(candidate -> unique.put(candidate.postId(), candidate));
        repository.findHighFollowerCandidates(userId, cursor, highFollowerThreshold, ttlDays, limit)
                .forEach(candidate -> unique.putIfAbsent(candidate.postId(), candidate));
        try {
            List<UUID> discoveryAuthors = identityClient.discover(100, bearerToken).stream()
                    .map(ProfileView::id)
                    .map(FeedUserIds::fromIdentityId)
                    .distinct()
                    .toList();
            repository.findDiscoveryCandidates(userId, discoveryAuthors, cursor, ttlDays, limit)
                    .forEach(candidate -> unique.putIfAbsent(candidate.postId(), candidate));
        } catch (RestClientException exception) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Discovery candidates could not be loaded.", exception);
        }
        return unique.values().stream()
                .sorted(Comparator.comparing(FeedCandidate::publishedAt).reversed()
                        .thenComparing(FeedCandidate::postId, Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    private PostView fetchVisiblePost(FeedCandidate candidate, String bearerToken) {
        try {
            return contentClient.findVisiblePost(candidate.postId().toString(), bearerToken).orElse(null);
        } catch (FeedException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Content visibility could not be verified.", exception);
        }
    }

    private Map<String, ProfileView> fetchProfiles(List<HydratedCandidate> candidates, String bearerToken) {
        List<String> authorIds = candidates.stream()
                .map(item -> item.post().authorId())
                .distinct()
                .toList();
        try {
            return identityClient.findProfiles(authorIds, bearerToken).stream()
                    .collect(Collectors.toMap(ProfileView::id, profile -> profile, (first, ignored) -> first));
        } catch (RestClientException exception) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Author profiles could not be hydrated.", exception);
        }
    }

    private List<ScoredCandidate> rank(
            String identityId,
            UUID userId,
            List<HydratedCandidate> candidates,
            String bearerToken) {
        List<Candidate> requestCandidates = candidates.stream()
                .map(item -> new Candidate(
                        item.post().id(),
                        item.post().authorId(),
                        item.post().publishedAt(),
                        item.candidate().score() > 0 ? 0.2 : 0.75,
                        0.5,
                        0.5,
                        0.5,
                        0.5,
                        0.5,
                        true,
                        0,
                        Instant.now(),
                        null,
                        item.post().hashtags() == null ? List.of() : item.post().hashtags(),
                        null))
                .toList();
        try {
            FeedRankingClient.ScoreResponse response =
                    rankingClient.score(new ScoreRequest(identityId, requestCandidates), bearerToken);
            if (response == null || response.candidates() == null) {
                throw new FeedException(HttpStatus.BAD_GATEWAY, "Ranking service returned an invalid response.");
            }
            return response.candidates();
        } catch (RestClientException exception) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Feed candidates could not be ranked.", exception);
        }
    }

    private Item toItem(HydratedCandidate hydrated, ProfileView profile, ScoredCandidate score) {
        PostView post = hydrated.post();
        List<Media> media = post.media() == null ? List.of() : post.media().stream()
                .map(item -> new Media(item.mediaId(), item.sortOrder(), item.altText()))
                .toList();
        return new Item(
                post.id(),
                post.authorId(),
                profile.displayName(),
                profile.handle(),
                post.caption(),
                post.postType(),
                post.visibility(),
                media,
                post.hashtags() == null ? List.of() : post.hashtags(),
                post.publishedAt(),
                score == null ? hydrated.candidate().score() : score.score(),
                score == null ? "baseline" : score.explanation());
    }

    private record HydratedCandidate(FeedCandidate candidate, PostView post) {
    }
}
