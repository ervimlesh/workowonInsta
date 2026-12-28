package in.india.social.feedtimeline.infrastructure.client;

import in.india.social.feedtimeline.domain.FeedException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class IdentityProfileClient {
    private static final ParameterizedTypeReference<List<ProfileView>> PROFILE_LIST =
            new ParameterizedTypeReference<>() { };

    private final RestClient client;

    public IdentityProfileClient(
            RestClient.Builder builder,
            @Value("${app.services.identity-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public List<ProfileView> findProfiles(List<String> identityIds, String bearerToken) {
        if (identityIds.isEmpty()) {
            return List.of();
        }
        List<ProfileView> profiles = client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/identity-profile/user/profiles")
                        .queryParam("ids", identityIds.toArray())
                        .build())
                .headers(headers -> headers.setBearerAuth(bearerToken))
                .retrieve()
                .body(PROFILE_LIST);
        if (profiles == null) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Identity service returned an empty profile response.");
        }
        return profiles;
    }

    public List<ProfileView> discover(int limit, String bearerToken) {
        List<ProfileView> profiles = client.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/v1/identity-profile/user/discover")
                        .queryParam("limit", limit)
                        .build())
                .headers(headers -> headers.setBearerAuth(bearerToken))
                .retrieve()
                .body(PROFILE_LIST);
        if (profiles == null) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Identity service returned an empty discovery response.");
        }
        return profiles;
    }

    public record ProfileView(String id, String displayName, String handle) {
    }
}
