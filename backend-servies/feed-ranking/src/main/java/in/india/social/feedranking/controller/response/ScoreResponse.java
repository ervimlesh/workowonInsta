package in.india.social.feedranking.controller.response;

import java.util.List;
import java.util.Map;

public record ScoreResponse(List<ScoredCandidate> candidates) {
    public record ScoredCandidate(
            String postId,
            double score,
            Map<String, Double> explanation,
            boolean featuresFresh,
            String policyName,
            int policyVersion,
            String experimentKey,
            String variantKey) {
    }
}
