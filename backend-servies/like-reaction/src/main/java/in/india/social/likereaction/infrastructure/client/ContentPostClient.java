package in.india.social.likereaction.infrastructure.client;

import in.india.social.likereaction.domain.ReactionException;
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

    public void requireVisiblePublishedPost(String postId, String bearerToken) {
        try {
            PostView post = client.get()
                    .uri("/api/v1/posts/{postId}", postId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PostView.class);
            if (post == null || !postId.equals(post.id()) || !"PUBLISHED".equalsIgnoreCase(post.status())) {
                throw new ReactionException(HttpStatus.NOT_FOUND, "Post is not available for reactions.");
            }
        } catch (HttpClientErrorException.NotFound exception) {
            throw new ReactionException(HttpStatus.NOT_FOUND, "Post is not available for reactions.", exception);
        } catch (RestClientException exception) {
            throw new ReactionException(HttpStatus.BAD_GATEWAY, "Post visibility could not be verified.", exception);
        }
    }

    private record PostView(String id, String status) {
    }
}
