package in.india.social.feedtimeline.controller;

import in.india.social.feedtimeline.application.FeedTimelineService;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/v1/feed")
public class InternalFeedController {
    private final FeedTimelineService service;

    public InternalFeedController(FeedTimelineService service) {
        this.service = service;
    }

    @PostMapping("/rebuild/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPERADMIN')")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Map<String, String> rebuild(
            @PathVariable @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
            String userId) {
        service.rebuild(userId);
        return Map.of("userId", userId, "status", "REBUILT");
    }
}
