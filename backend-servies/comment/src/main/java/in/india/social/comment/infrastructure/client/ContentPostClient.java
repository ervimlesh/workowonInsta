package in.india.social.comment.infrastructure.client;

import in.india.social.comment.domain.CommentException;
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

    public PostPolicy requireVisiblePost(String postId, String bearerToken) {
        try {
            PostPolicy post = client.get()
                    .uri("/api/v1/posts/{postId}", postId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(PostPolicy.class);
            if (post == null || !postId.equals(post.id()) || !"PUBLISHED".equalsIgnoreCase(post.status())) {
                throw new CommentException(HttpStatus.NOT_FOUND, "Post is not available for comments.");
            }
            return post;
        } catch (HttpClientErrorException.NotFound exception) {
            throw new CommentException(HttpStatus.NOT_FOUND, "Post is not available for comments.", exception);
        } catch (RestClientException exception) {
            throw new CommentException(HttpStatus.BAD_GATEWAY, "Post visibility could not be verified.", exception);
        }
    }

    public record PostPolicy(String id, String authorId, String status, String commentsPolicy) {
    }
}
