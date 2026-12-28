package in.india.social.stories.application;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Component
public class SocialGraphClient {
    private final RestClient client;

    public SocialGraphClient(RestClient.Builder builder, @Value("${app.social-graph.url}") String graphUrl) {
        this.client = builder.baseUrl(graphUrl).build();
    }

    public Relationship relationship(UUID ownerId, String bearerToken) {
        try {
            Relationship response = client.get()
                    .uri("/api/v1/social-graph/users/{ownerId}/relationship", ownerId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(Relationship.class);
            if (response == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Social Graph returned an empty relationship.");
            }
            return response;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Social Graph is unavailable.", exception);
        }
    }

    public record Relationship(boolean following, boolean blockedByMe, boolean blockedYou) {
    }
}
