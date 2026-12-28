package in.india.social.sharesave.infrastructure.client;

import in.india.social.sharesave.domain.ShareSaveException;
import in.india.social.sharesave.application.port.PostVisibilityPort;
import in.india.social.sharesave.application.port.PostVisibilityPort.VisiblePost;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class ContentPostClient implements PostVisibilityPort {
    private final RestClient client;

    public ContentPostClient(RestClient.Builder builder, @Value("${app.services.content-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public VisiblePost requireVisiblePublishedPost(java.util.UUID postId, String bearerToken) {
        try {
            PostView post = client.get()
                    .uri("/api/v1/posts/{postId}", postId.toString())
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PostView.class);
            if (post == null || !postId.toString().equals(post.id())
                    || !"PUBLISHED".equalsIgnoreCase(post.status())) {
                throw new ShareSaveException(HttpStatus.NOT_FOUND, "Post is not available for sharing or saving.");
            }
            return new VisiblePost(post.id(), post.authorId(), post.status());
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Post is not available for sharing or saving.", exception);
        } catch (HttpClientErrorException.Forbidden exception) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Post is not available for sharing or saving.", exception);
        } catch (RestClientException exception) {
            throw new ShareSaveException(HttpStatus.BAD_GATEWAY, "Post visibility could not be verified.", exception);
        }
    }

    public record PostView(String id, String authorId, String status) {
    }
}
