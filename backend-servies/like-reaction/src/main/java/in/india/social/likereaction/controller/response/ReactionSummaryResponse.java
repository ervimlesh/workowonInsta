package in.india.social.likereaction.controller.response;

import java.util.Map;

public record ReactionSummaryResponse(
        String postId,
        long likeCount,
        long otherCount,
        Map<String, Long> countsByType) {
    public ReactionSummaryResponse {
        countsByType = Map.copyOf(countsByType);
    }
}
