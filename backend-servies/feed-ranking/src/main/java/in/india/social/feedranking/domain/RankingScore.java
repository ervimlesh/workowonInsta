package in.india.social.feedranking.domain;

import java.util.Map;

public record RankingScore(
        String postId,
        double score,
        Map<String, Double> components,
        boolean featuresFresh,
        String policyName,
        int policyVersion,
        String experimentKey,
        String variantKey) {
}
