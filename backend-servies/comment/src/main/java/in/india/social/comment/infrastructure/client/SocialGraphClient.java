package in.india.social.comment.infrastructure.client;

import in.india.social.comment.domain.CommentException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class SocialGraphClient {
    private final RestClient client;

    public SocialGraphClient(
            RestClient.Builder builder,
            @Value("${app.services.social-graph-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public Relationship relationship(String targetUserId, String bearerToken) {
        try {
            Relationship relationship = client.get()
                    .uri("/api/v1/social-graph/users/{userId}/relationship", targetUserId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(Relationship.class);
            if (relationship == null) {
                throw new CommentException(HttpStatus.BAD_GATEWAY, "Social Graph returned an empty relationship.");
            }
            return relationship;
        } catch (CommentException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new CommentException(HttpStatus.BAD_GATEWAY, "Block and follow state could not be verified.", exception);
        }
    }

    public record Relationship(boolean following, boolean blockedByMe, boolean blockedYou) {
    }
}
