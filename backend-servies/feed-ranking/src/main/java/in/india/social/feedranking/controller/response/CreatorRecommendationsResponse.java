package in.india.social.feedranking.controller.response;

import java.util.List;

public record CreatorRecommendationsResponse(List<Creator> creators) {
    public record Creator(
            String id,
            String displayName,
            String handle,
            double score,
            String explanation) {
    }
}
