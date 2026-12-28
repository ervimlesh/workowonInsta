package in.india.social.contentpost.business;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class SocialGraphAccessClient {
    private final RestClient restClient;

    public SocialGraphAccessClient(
            RestClient.Builder builder,
            @Value("${app.services.social-graph-url}") String serviceUrl) {
        this.restClient = builder.baseUrl(serviceUrl).build();
    }

    public Relationship relationship(String userId, String bearerToken) {
        try {
            return restClient.get()
                    .uri("/api/v1/social-graph/users/{userId}/relationship", userId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .body(Relationship.class);
        } catch (RestClientException exception) {
            throw new ContentPostException(ContentPostException.Reason.SERVICE_UNAVAILABLE);
        }
    }

    public record Relationship(
            boolean following,
            boolean blockedByMe,
            boolean blockedYou) {
    }
}
