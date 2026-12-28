package in.india.social.feedtimeline.infrastructure.client;

import in.india.social.feedtimeline.domain.FeedException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ContentPostClient {
    private final RestClient client;

    public ContentPostClient(
            RestClient.Builder builder,
            @Value("${app.services.content-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public Optional<PostView> findVisiblePost(String postId, String bearerToken) {
        try {
            PostView post = client.get()
                    .uri("/api/v1/posts/{postId}", postId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PostView.class);
            if (post == null) {
                throw new FeedException(HttpStatus.BAD_GATEWAY, "Content service returned an empty post response.");
            }
            return Optional.of(post);
        } catch (HttpClientErrorException.NotFound exception) {
            return Optional.empty();
        } catch (RestClientException exception) {
            throw new FeedException(HttpStatus.BAD_GATEWAY, "Content visibility could not be verified.", exception);
        }
    }

    public record PostView(
            String id,
            String authorId,
            String caption,
            String postType,
            String visibility,
            String status,
            List<MediaView> media,
            List<String> hashtags,
            Instant publishedAt) {
    }

    public record MediaView(String mediaId, int sortOrder, String altText) {
    }
}
