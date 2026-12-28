package in.india.social.feedtimeline.controller;

import in.india.social.feedtimeline.application.FeedTimelineService;
import in.india.social.feedtimeline.controller.response.FeedPageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
public class FeedTimelineController {
    private final FeedTimelineService service;

    public FeedTimelineController(FeedTimelineService service) {
        this.service = service;
    }

    @GetMapping("/feed/home")
    public FeedPageResponse home(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) @Size(max = 512) String cursor,
            @RequestParam(defaultValue = "30") @Min(1) @Max(100) int limit) {
        return service.home(jwt.getClaimAsString("userId"), cursor, limit, jwt.getTokenValue());
    }

    @GetMapping({"/feed/capabilities", "/feed-timeline/capabilities"})
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "feed-timeline",
                "status", "ACTIVE",
                "responsibility", "Fanout, cursor pagination, eligibility filtering, ranking and read-model hydration.");
    }
}