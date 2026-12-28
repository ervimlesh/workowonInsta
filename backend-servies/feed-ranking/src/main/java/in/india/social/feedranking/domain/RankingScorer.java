package in.india.social.feedranking.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class RankingScorer {
    private RankingScorer() {
    }

    public static Optional<RankingScore> score(
            RankingCandidate candidate,
            RankingPolicy policy,
            double feedbackSignal,
            String experimentKey,
            String variantKey,
            Instant now,
            long featureFreshnessSeconds) {
        if (!candidate.safetyEligible() || candidate.riskScore() >= 1) {
            return Optional.empty();
        }
        boolean fresh = candidate.featureTimestamp() != null
                && !candidate.featureTimestamp().isAfter(now)
                && Duration.between(candidate.featureTimestamp(), now).getSeconds() <= featureFreshnessSeconds;
        double hoursOld = Math.max(0, Duration.between(candidate.publishedAt(), now).toSeconds()) / 3600.0;
        double freshness = Math.exp(-hoursOld / 24.0);
        double relationship = fresh ? unit(candidate.relationshipScore()) : 0.5;
        double language = fresh ? unit(candidate.languageMatch()) : 0.5;
        double topic = fresh ? unit(candidate.topicMatch()) : 0.5;
        double locality = fresh ? unit(candidate.localityMatch()) : 0.5;
        double quality = fresh ? unit(candidate.qualityScore()) : 0.5;
        double engagement = fresh ? unit(candidate.engagementRate()) : 0.5;
        double feedback = Math.max(-1, Math.min(1, feedbackSignal));
        Map<String, Double> weights = variantWeights(policy.weights(), variantKey);
        Map<String, Double> components = new LinkedHashMap<>();
        components.put("freshness", freshness * weight(weights, "freshness"));
        components.put("relationship", relationship * weight(weights, "relationship"));
        components.put("language", language * weight(weights, "language"));
        components.put("topic", topic * weight(weights, "topic"));
        components.put("locality", locality * weight(weights, "locality"));
        components.put("quality", quality * weight(weights, "quality"));
        components.put("engagement", engagement * weight(weights, "engagement"));
        components.put("feedback", feedback * weight(weights, "feedback"));
        components.put("safetyPenalty", -unit(candidate.riskScore()) * weight(weights, "safetyPenalty"));
        double score = Math.max(0, components.values().stream().mapToDouble(Double::doubleValue).sum());
        return Optional.of(new RankingScore(
                candidate.postId(),
                score,
                Map.copyOf(components),
                fresh,
                policy.name(),
                policy.version(),
                experimentKey,
                variantKey));
    }

    private static Map<String, Double> variantWeights(Map<String, Double> base, String variant) {
        Map<String, Double> adjusted = new LinkedHashMap<>(base);
        if ("RECENCY".equalsIgnoreCase(variant)) {
            adjusted.computeIfPresent("freshness", (key, value) -> value * 1.25);
            adjusted.computeIfPresent("relationship", (key, value) -> value * 0.9);
        } else if ("RELATIONSHIP".equalsIgnoreCase(variant)) {
            adjusted.computeIfPresent("relationship", (key, value) -> value * 1.25);
            adjusted.computeIfPresent("freshness", (key, value) -> value * 0.9);
        }
        return adjusted;
    }

    private static double weight(Map<String, Double> weights, String key) {
        return Math.max(0, Math.min(1, weights.getOrDefault(key, 0.0)));
    }

    private static double unit(double value) {
        return Double.isFinite(value) ? Math.max(0, Math.min(1, value)) : 0;
    }
}
