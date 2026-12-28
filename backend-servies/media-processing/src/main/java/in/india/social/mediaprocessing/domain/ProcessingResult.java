package in.india.social.mediaprocessing.domain;

import java.util.List;
import java.util.Map;

public record ProcessingResult(
        List<ProcessedVariant> variants,
        List<ProcessedArtifact> artifacts,
        Map<String, Object> metadata) {
}
