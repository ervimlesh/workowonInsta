package in.india.social.sharesave.application.port;

import java.util.UUID;

public interface PostVisibilityPort {
    VisiblePost requireVisiblePublishedPost(UUID postId, String bearerToken);

    record VisiblePost(String id, String authorId, String status) {
    }
}
