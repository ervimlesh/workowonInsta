package in.india.social.trustsafety.controller;

import in.india.social.trustsafety.business.ModerationBusiness;
import in.india.social.trustsafety.business.ModerationBusiness.ModerationRequest;
import in.india.social.trustsafety.business.ModerationBusiness.ModerationResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/trust-safety")
public class TrustSafetyController {
    private final ModerationBusiness moderationBusiness;

    public TrustSafetyController(ModerationBusiness moderationBusiness) {
        this.moderationBusiness = moderationBusiness;
    }

    @GetMapping("/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "trust-safety",
                "status", "ACTIVE",
                "responsibility", "Authenticated content moderation decisions and audit records.");
    }

    @PostMapping("/moderation/check")
    public ModerationResponse check(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ModerationRequest request) {
        String authenticatedUserId = jwt.getClaimAsString("userId");
        if (!request.authorId().equals(authenticatedUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Authors may only submit their own content.");
        }
        return moderationBusiness.check(request);
    }
}
