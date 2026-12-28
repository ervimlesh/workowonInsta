package in.india.social.reelsshortvideo.infrastructure.client;

import in.india.social.reelsshortvideo.domain.ShortVideoException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
public class ModerationClient {
    private static final Logger LOG = LoggerFactory.getLogger(ModerationClient.class);
    private final RestClient client;

    public ModerationClient(RestClient.Builder builder, @Value("${app.trust-safety-url}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public Decision check(String authorId, String videoId, String caption, String bearerToken) {
        try {
            return client.post().uri("/api/v1/trust-safety/moderation/check")
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .body(new ModerationRequest(authorId, videoId, caption, List.of()))
                    .retrieve().body(Decision.class);
        } catch (HttpStatusCodeException exception) {
            LOG.warn("Trust & Safety rejected moderation request for videoId={} with status={}",
                    videoId, exception.getStatusCode());
            HttpStatus status = exception.getStatusCode().is4xxClientError()
                    ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.BAD_GATEWAY;
            throw new ShortVideoException(status,
                    "Trust & Safety moderation request failed (" + exception.getStatusCode().value() + ").", exception);
        } catch (ResourceAccessException exception) {
            LOG.error("Trust & Safety is unavailable while moderating videoId={}", videoId, exception);
            throw new ShortVideoException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Trust & Safety moderation service is unavailable.", exception);
        }
    }

    public record ModerationRequest(String authorId, String postId, String caption, List<String> hashtags) {
    }

    public record Decision(boolean approved, String decisionId, String reason) {
    }
}
