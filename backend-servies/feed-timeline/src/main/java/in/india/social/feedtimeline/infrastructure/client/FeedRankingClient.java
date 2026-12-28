package in.india.social.feedtimeline.infrastructure.client;

import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class FeedRankingClient {
    private static final ParameterizedTypeReference<ScoreResponse> SCORE_RESPONSE =
            new ParameterizedTypeReference<>() { };

    private final RestClient client;

    public FeedRankingClient(
            RestClient.Builder builder,
            @Value("${app.services.ranking-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public ScoreResponse score(ScoreRequest request, String bearerToken) {
        return client.post()
                .uri("/internal/v1/ranking/score")
                .headers(headers -> headers.setBearerAuth(bearerToken))
                .body(request)
                .retrieve()
                .body(SCORE_RESPONSE);
    }

    public record ScoreRequest(String userId, List<Candidate> candidates) {
    }

    public record Candidate(
            String postId,
            String authorId,
            Instant publishedAt,
            double relationshipScore,
            double languageMatch,
            double topicMatch,
            double localityMatch,
            double qualityScore,
            double engagementRate,
            boolean safetyEligible,
            double riskScore,
            Instant featureTimestamp,
            String languageCode,
            List<String> topicCodes,
            String localityCode) {
    }

    public record ScoreResponse(List<ScoredCandidate> candidates) {
    }

    public record ScoredCandidate(String postId, double score, String explanation) {
    }
}
