package in.india.social.feedranking.controller.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record ScoreRequest(
        @NotBlank @Size(max = 64) String userId,
        @NotEmpty @Size(max = 500) List<@Valid Candidate> candidates) {

    public record Candidate(
            @NotBlank @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
            String postId,
            @NotBlank @Size(max = 64) String authorId,
            @NotNull Instant publishedAt,
            @DecimalMin("0.0") @DecimalMax("1.0") double relationshipScore,
            @DecimalMin("0.0") @DecimalMax("1.0") double languageMatch,
            @DecimalMin("0.0") @DecimalMax("1.0") double topicMatch,
            @DecimalMin("0.0") @DecimalMax("1.0") double localityMatch,
            @DecimalMin("0.0") @DecimalMax("1.0") double qualityScore,
            @DecimalMin("0.0") @DecimalMax("1.0") double engagementRate,
            boolean safetyEligible,
            @DecimalMin("0.0") @DecimalMax("1.0") double riskScore,
            Instant featureTimestamp,
            String languageCode,
            @Size(max = 30) List<@Size(max = 64) String> topicCodes,
            @Size(max = 16) String localityCode) {
    }
}
