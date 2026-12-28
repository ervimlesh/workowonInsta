package in.india.social.searchdiscovery.infrastructure.client;

import in.india.social.searchdiscovery.domain.SearchException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class IdentityProfileClient {
    private final RestClient client;

    public IdentityProfileClient(
            RestClient.Builder builder,
            @Value("${app.services.identity-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public List<PublicProfile> publicProfiles(List<String> ids, String bearerToken) {
        if (ids.isEmpty()) {
            return List.of();
        }
        try {
            PublicProfile[] profiles = client.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/api/v1/identity-profile/user/profiles")
                            .queryParam("ids", String.join(",", ids))
                            .build())
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PublicProfile[].class);
            return profiles == null ? List.of() : List.of(profiles);
        } catch (RestClientException exception) {
            throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "Public profiles could not be verified.", exception);
        }
    }

    public record PublicProfile(String id, String displayName, String handle) {
    }
}
