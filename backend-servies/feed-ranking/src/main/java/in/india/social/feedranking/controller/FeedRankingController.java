package in.india.social.feedranking.controller;

import in.india.social.feedranking.application.RankingService;
import in.india.social.feedranking.controller.response.CreatorRecommendationsResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1")
public class FeedRankingController {
    private final RankingService service;

    public FeedRankingController(RankingService service) {
        this.service = service;
    }

    @GetMapping("/recommendations/creators")
    public CreatorRecommendationsResponse creators(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.recommendCreators(jwt.getClaimAsString("userId"), jwt.getTokenValue(), limit);
    }

    @GetMapping({"/feed-ranking/capabilities", "/ranking/capabilities"})
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "feed-ranking",
                "status", "ACTIVE",
                "responsibility", "Explainable relevance scoring, stable experiments and creator recommendations.");
    }
}