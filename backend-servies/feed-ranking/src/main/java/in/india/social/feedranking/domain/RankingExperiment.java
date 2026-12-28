package in.india.social.feedranking.domain;

import java.math.BigDecimal;

public record RankingExperiment(String experimentKey, String variantKey, BigDecimal allocationPercent) {
}
