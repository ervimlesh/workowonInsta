package in.india.social.searchdiscovery.infrastructure.client;

import in.india.social.searchdiscovery.domain.SearchException;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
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

    public PostView visiblePublishedPublicPost(String postId, String bearerToken) {
        try {
            PostView post = client.get()
                    .uri("/api/v1/posts/{postId}", postId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PostView.class);
            if (post == null) {
                return null;
            }
            if (!"PUBLISHED".equalsIgnoreCase(post.status())
                    || !"PUBLIC".equalsIgnoreCase(post.visibility())) {
                return null;
            }
            return post;
        } catch (HttpClientErrorException.NotFound exception) {
            return null;
        } catch (RestClientException exception) {
            throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "Post visibility could not be verified.", exception);
        }
    }

    public record PostView(
            String id,
            String authorId,
            String caption,
            String visibility,
            String status,
            List<String> hashtags,
            List<MediaView> media,
            Instant publishedAt) {
    }

    public record MediaView(String mediaId, int sortOrder, String altText) {
    }
}
