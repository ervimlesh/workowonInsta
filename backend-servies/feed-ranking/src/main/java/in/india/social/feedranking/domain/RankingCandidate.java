package in.india.social.feedranking.domain;

import java.time.Instant;

public record RankingCandidate(
        String postId,
        String authorId,
        Instant publishedAt,
        double relationshipScore,
        double languageMatch,
        double topicMatch,
        double localityMatch,
        double qualityScore,
        double engagementRate,
        boolean safetyEligible,
        double riskScore,
        Instant featureTimestamp) {
}
