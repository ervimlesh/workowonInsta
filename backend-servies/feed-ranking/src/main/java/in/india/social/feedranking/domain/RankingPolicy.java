package in.india.social.feedranking.domain;

import java.util.Map;

public record RankingPolicy(String name, int version, Map<String, Double> weights) {
    public RankingPolicy {
        weights = Map.copyOf(weights);
    }
}
