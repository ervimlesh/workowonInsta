package in.india.social.feedranking.infrastructure.client;

import in.india.social.feedranking.domain.RankingException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class IdentityDiscoveryClient {
    private static final ParameterizedTypeReference<List<Profile>> PROFILES =
            new ParameterizedTypeReference<>() { };

    private final RestClient client;

    public IdentityDiscoveryClient(
            RestClient.Builder builder,
            @Value("${app.services.identity-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public List<Profile> discover(int limit, String bearerToken) {
        List<Profile> profiles = client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/identity-profile/user/discover")
                        .queryParam("limit", limit)
                        .build())
                .headers(headers -> headers.setBearerAuth(bearerToken))
                .retrieve()
                .body(PROFILES);
        if (profiles == null) {
            throw new RankingException(HttpStatus.BAD_GATEWAY, "Identity service returned an empty discovery response.");
        }
        return profiles;
    }

    public record Profile(String id, String displayName, String handle) {
    }
}
