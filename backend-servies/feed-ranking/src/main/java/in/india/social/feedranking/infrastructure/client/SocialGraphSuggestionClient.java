package in.india.social.feedranking.infrastructure.client;

import in.india.social.feedranking.domain.RankingException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class SocialGraphSuggestionClient {
    private static final ParameterizedTypeReference<List<Suggestion>> SUGGESTIONS =
            new ParameterizedTypeReference<>() { };

    private final RestClient client;

    public SocialGraphSuggestionClient(
            RestClient.Builder builder,
            @Value("${app.services.social-graph-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public List<Suggestion> suggestions(List<String> candidateIds, String bearerToken) {
        if (candidateIds.isEmpty()) {
            return List.of();
        }
        List<Suggestion> suggestions = client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/social-graph/me/suggestions")
                        .queryParam("candidateIds", candidateIds.toArray())
                        .build())
                .headers(headers -> headers.setBearerAuth(bearerToken))
                .retrieve()
                .body(SUGGESTIONS);
        if (suggestions == null) {
            throw new RankingException(HttpStatus.BAD_GATEWAY, "Social Graph returned an empty suggestions response.");
        }
        return suggestions;
    }

    public record Suggestion(String userId, long mutualFollowingCount) {
    }
}
