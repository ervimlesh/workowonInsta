package in.india.social.feedranking.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RankingScorerTest {
    private final RankingPolicy policy = new RankingPolicy("baseline", 1, Map.of(
            "freshness", 0.2,
            "relationship", 0.2,
            "language", 0.1,
            "topic", 0.1,
            "locality", 0.1,
            "quality", 0.1,
            "engagement", 0.1,
            "feedback", 0.05,
            "safetyPenalty", 0.2));
    private final Instant now = Instant.parse("2026-01-01T01:00:00Z");

    @Test
    void excludesIneligibleContentBeforeScoring() {
        RankingCandidate candidate = candidate(false, 0, now);

        assertTrue(RankingScorer.score(candidate, policy, 0, null, null, now, 3600).isEmpty());
    }

    @Test
    void staleFeaturesAreNeutralizedAndFeedbackIsBounded() {
        RankingCandidate candidate = candidate(true, 0.1, now.minusSeconds(7200));

        RankingScore score = RankingScorer.score(candidate, policy, 5, null, null, now, 3600).orElseThrow();

        assertFalse(score.featuresFresh());
        assertEquals(0.1, score.components().get("relationship"), 0.000001);
        assertEquals(0.05, score.components().get("feedback"), 0.000001);
    }

    private RankingCandidate candidate(boolean eligible, double risk, Instant featuresAt) {
        return new RankingCandidate(
                "10000000-0000-0000-0000-000000000001",
                "20000000-0000-0000-0000-000000000001",
                now.minusSeconds(3600),
                0.9,
                0.8,
                0.7,
                0.6,
                0.5,
                0.4,
                eligible,
                risk,
                featuresAt);
    }
}
