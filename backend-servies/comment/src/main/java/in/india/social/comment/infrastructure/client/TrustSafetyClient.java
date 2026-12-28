package in.india.social.comment.infrastructure.client;

import in.india.social.comment.domain.CommentException;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class TrustSafetyClient {
    private final RestClient client;

    public TrustSafetyClient(
            RestClient.Builder builder,
            @Value("${app.services.trust-safety-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public ModerationDecision evaluate(String authorId, String postId, String body, String bearerToken) {
        try {
            ModerationDecision result = client.post()
                    .uri("/api/v1/trust-safety/moderation/check")
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .body(new ModerationRequest(authorId, postId, body, List.of()))
                    .retrieve()
                    .body(ModerationDecision.class);
            if (result == null) {
                throw new CommentException(HttpStatus.BAD_GATEWAY, "Trust & Safety returned an empty moderation result.");
            }
            return result;
        } catch (CommentException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new CommentException(HttpStatus.BAD_GATEWAY, "Comment moderation could not be completed.", exception);
        }
    }

    private record ModerationRequest(String authorId, String postId, String caption, List<String> hashtags) {
    }

    public record ModerationDecision(boolean approved, String decisionId, String reason) {
    }
}
