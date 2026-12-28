package in.india.social.contentpost.business;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ModerationClient {
    private final RestClient restClient;

    public ModerationClient(
            RestClient.Builder builder,
            @Value("${app.services.trust-safety-url}") String serviceUrl) {
        this.restClient = builder.baseUrl(serviceUrl).build();
    }

    public void requireApproved(String authorId, String postId, String caption, List<String> hashtags, String token) {
        try {
            ModerationDecision decision = restClient.post()
                    .uri("/api/v1/trust-safety/moderation/check")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .body(new ModerationRequest(authorId, postId, caption, hashtags))
                    .retrieve()
                    .body(ModerationDecision.class);
            if (decision == null || !decision.approved()) {
                throw new ContentPostException(ContentPostException.Reason.MODERATION_REJECTED);
            }
        } catch (ContentPostException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ContentPostException(ContentPostException.Reason.SERVICE_UNAVAILABLE);
        }
    }

    private record ModerationRequest(String authorId, String postId, String caption, List<String> hashtags) {
    }

    private record ModerationDecision(boolean approved, String decisionId, String reason) {
    }
}
