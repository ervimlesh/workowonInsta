package in.india.social.feedranking.application;

import in.india.social.feedranking.controller.request.ScoreRequest;
import in.india.social.feedranking.controller.response.CreatorRecommendationsResponse;
import in.india.social.feedranking.controller.response.CreatorRecommendationsResponse.Creator;
import in.india.social.feedranking.controller.response.ScoreResponse;
import in.india.social.feedranking.controller.response.ScoreResponse.ScoredCandidate;
import in.india.social.feedranking.domain.RankingCandidate;
import in.india.social.feedranking.domain.RankingException;
import in.india.social.feedranking.domain.RankingExperiment;
import in.india.social.feedranking.domain.RankingPolicy;
import in.india.social.feedranking.domain.RankingScore;
import in.india.social.feedranking.domain.RankingScorer;
import in.india.social.feedranking.infrastructure.cache.RankingFeedbackCache;
import in.india.social.feedranking.infrastructure.cache.RankingFeedbackCache.UserPreferences;
import in.india.social.feedranking.infrastructure.client.IdentityDiscoveryClient;
import in.india.social.feedranking.infrastructure.client.IdentityDiscoveryClient.Profile;
import in.india.social.feedranking.infrastructure.client.SocialGraphSuggestionClient;
import in.india.social.feedranking.infrastructure.client.SocialGraphSuggestionClient.Suggestion;
import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository;
import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository.ExperimentRow;
import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository.PolicyRow;
import in.india.social.feedranking.security.RankingUserIds;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class RankingService {
    private static final List<String> WEIGHT_KEYS = List.of(
            "freshness", "relationship", "language", "topic", "locality",
            "quality", "engagement", "feedback", "safetyPenalty");

    private final RankingRepository repository;
    private final RankingFeedbackCache feedbackCache;
    private final IdentityDiscoveryClient identityClient;
    private final SocialGraphSuggestionClient socialGraphClient;
    private final ObjectMapper objectMapper;
    private final int maxCandidates;
    private final long featureFreshnessSeconds;

    public RankingService(
            RankingRepository repository,
            RankingFeedbackCache feedbackCache,
            IdentityDiscoveryClient identityClient,
            SocialGraphSuggestionClient socialGraphClient,
            ObjectMapper objectMapper,
            @Value("${app.ranking.max-candidates:500}") int maxCandidates,
            @Value("${app.ranking.feature-freshness-seconds:21600}") long featureFreshnessSeconds) {
        this.repository = repository;
        this.feedbackCache = feedbackCache;
        this.identityClient = identityClient;
        this.socialGraphClient = socialGraphClient;
        this.objectMapper = objectMapper;
        this.maxCandidates = Math.max(1, Math.min(maxCandidates, 500));
        this.featureFreshnessSeconds = Math.max(1, featureFreshnessSeconds);
    }

    @Transactional
    public ScoreResponse score(ScoreRequest request) {
        UUID userId = RankingUserIds.fromIdentityId(request.userId());
        Instant now = Instant.now();
        PolicyRow policyRow = repository.activePolicy();
        RankingPolicy policy = parsePolicy(policyRow);
        Map<String, String> assignment = experimentAssignment(userId, repository.activeExperiments(now));
        UserPreferences preferences = feedbackCache.preferences(userId);
        String experimentKey = assignment.getOrDefault("key", null);
        String variantKey = assignment.getOrDefault("variant", null);
        List<RankingScore> scores = new ArrayList<>();

        for (ScoreRequest.Candidate candidate : request.candidates().stream().limit(maxCandidates).toList()) {
            UUID postId = UUID.fromString(candidate.postId());
            UUID authorId = RankingUserIds.fromIdentityId(candidate.authorId());
            double languageMatch = languageMatch(candidate, preferences);
            double topicMatch = topicMatch(candidate, preferences);
            double localityMatch = localityMatch(candidate, preferences);
            RankingCandidate domainCandidate = new RankingCandidate(
                    postId.toString(),
                    authorId.toString(),
                    candidate.publishedAt(),
                    candidate.relationshipScore(),
                    languageMatch,
                    topicMatch,
                    localityMatch,
                    candidate.qualityScore(),
                    candidate.engagementRate(),
                    candidate.safetyEligible(),
                    candidate.riskScore(),
                    candidate.featureTimestamp());
            double feedback = feedbackCache.signal(userId, postId);
            RankingScorer.score(
                    domainCandidate, policy, feedback, experimentKey, variantKey, now, featureFreshnessSeconds)
                    .ifPresent(score -> {
                        scores.add(score);
                        repository.saveScore(
                                userId,
                                postId,
                                score.components().get("relationship"),
                                score.components().get("freshness"),
                                score.components().get("engagement"),
                                score.components().get("quality"),
                                score.components().get("safetyPenalty"),
                                score.score(),
                                policy.name() + ":" + policy.version());
                    });
        }
        scores.sort(Comparator.comparingDouble(RankingScore::score).reversed()
                .thenComparing(RankingScore::postId));
        enqueueDecision(userId, policy, scores);
        return new ScoreResponse(scores.stream().map(this::toResponse).toList());
    }

    public CreatorRecommendationsResponse recommendCreators(String identityId, String bearerToken, int limit) {
        int boundedLimit = Math.max(1, Math.min(limit, 50));
        List<Profile> profiles;
        try {
            profiles = identityClient.discover(100, bearerToken);
            List<String> ids = profiles.stream().map(Profile::id).toList();
            List<Suggestion> suggestions = socialGraphClient.suggestions(ids, bearerToken);
            Map<String, Long> mutualCounts = suggestions.stream()
                    .collect(Collectors.toMap(Suggestion::userId, Suggestion::mutualFollowingCount, Math::max));
            return new CreatorRecommendationsResponse(profiles.stream()
                    .filter(profile -> mutualCounts.containsKey(profile.id()))
                    .map(profile -> {
                        long mutual = mutualCounts.get(profile.id());
                        double score = 1 - Math.exp(-Math.min(mutual, 100) / 5.0);
                        return new Creator(profile.id(), profile.displayName(), profile.handle(), score,
                                "mutual-following-count:" + mutual);
                    })
                    .sorted(Comparator.comparingDouble(Creator::score).reversed().thenComparing(Creator::id))
                    .limit(boundedLimit)
                    .toList());
        } catch (RestClientException exception) {
            throw new RankingException(HttpStatus.BAD_GATEWAY, "Creator recommendations could not be hydrated.", exception);
        }
    }

    private RankingPolicy parsePolicy(PolicyRow policy) {
        try {
            JsonNode root = objectMapper.readTree(policy.policyJson()).path("weights");
            Map<String, Double> weights = new LinkedHashMap<>();
            for (String key : WEIGHT_KEYS) {
                weights.put(key, root.path(key).asDouble(0));
            }
            return new RankingPolicy(policy.name(), policy.version(), weights);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Active ranking policy JSON is invalid.", exception);
        }
    }

    private double languageMatch(ScoreRequest.Candidate candidate, UserPreferences preferences) {
        if (candidate.languageCode() == null || preferences.languages().isEmpty()) {
            return candidate.languageMatch();
        }
        return preferences.languages().contains(candidate.languageCode().toLowerCase(java.util.Locale.ROOT)) ? 1 : 0;
    }

    private double topicMatch(ScoreRequest.Candidate candidate, UserPreferences preferences) {
        if (candidate.topicCodes() == null || candidate.topicCodes().isEmpty() || preferences.topics().isEmpty()) {
            return candidate.topicMatch();
        }
        long matched = candidate.topicCodes().stream()
                .map(topic -> topic.toLowerCase(java.util.Locale.ROOT))
                .distinct()
                .filter(preferences.topics()::contains)
                .count();
        return (double) matched / candidate.topicCodes().stream().distinct().count();
    }

    private double localityMatch(ScoreRequest.Candidate candidate, UserPreferences preferences) {
        if (candidate.localityCode() == null || preferences.localityCode() == null) {
            return candidate.localityMatch();
        }
        return preferences.localityCode().equals(candidate.localityCode().toUpperCase(java.util.Locale.ROOT)) ? 1 : 0;
    }

    private Map<String, String> experimentAssignment(UUID userId, List<ExperimentRow> experiments) {
        Map<String, List<ExperimentRow>> grouped = experiments.stream()
                .collect(Collectors.groupingBy(
                        ExperimentRow::experimentKey,
                        LinkedHashMap::new,
                        Collectors.toList()));
        if (grouped.isEmpty()) {
            return Map.of();
        }
        Map.Entry<String, List<ExperimentRow>> experiment = grouped.entrySet().iterator().next();
        long bucket = stableBucket(userId, experiment.getKey());
        double allocation = 0;
        for (ExperimentRow variant : experiment.getValue()) {
            allocation += variant.allocationPercent().doubleValue() * 100;
            if (bucket < allocation) {
                return Map.of("key", experiment.getKey(), "variant", variant.variantKey());
            }
        }
        return Map.of("key", experiment.getKey(), "variant", "CONTROL");
    }

    private long stableBucket(UUID userId, String experimentKey) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((userId + ":" + experimentKey).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return Integer.toUnsignedLong(ByteBuffer.wrap(digest).getInt()) % 10_000;
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private void enqueueDecision(UUID userId, RankingPolicy policy, List<RankingScore> scores) {
        UUID eventId = UUID.randomUUID();
        List<DecisionItem> items = scores.stream()
                .map(score -> new DecisionItem(
                        score.postId(),
                        score.score(),
                        score.components(),
                        score.featuresFresh(),
                        score.experimentKey(),
                        score.variantKey()))
                .toList();
        try {
            String payload = objectMapper.writeValueAsString(
                    new DecisionPayload(userId.toString(), policy.name(), policy.version(), items));
            repository.enqueueDecision(eventId, userId, payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Ranking decision event could not be serialized.", exception);
        }
    }

    private ScoredCandidate toResponse(RankingScore score) {
        return new ScoredCandidate(
                score.postId(),
                score.score(),
                score.components(),
                score.featuresFresh(),
                score.policyName(),
                score.policyVersion(),
                score.experimentKey(),
                score.variantKey());
    }

    private record DecisionPayload(String userId, String policyName, int policyVersion, List<DecisionItem> decisions) {
    }

    private record DecisionItem(
            String postId,
            double score,
            Map<String, Double> explanation,
            boolean featuresFresh,
            String experimentKey,
            String variantKey) {
    }
}
