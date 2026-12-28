package in.india.social.feedranking.controller;

import in.india.social.feedranking.application.RankingService;
import in.india.social.feedranking.controller.request.ScoreRequest;
import in.india.social.feedranking.controller.response.ScoreResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/internal/v1/ranking")
public class InternalRankingController {
    private final RankingService service;

    public InternalRankingController(RankingService service) {
        this.service = service;
    }

    @PostMapping("/score")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN', 'SUPERADMIN')")
    @ResponseStatus(HttpStatus.OK)
    public ScoreResponse score(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ScoreRequest request) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        boolean administrator = roles != null
                && (roles.contains("ADMIN") || roles.contains("SUPERADMIN"));
        if (!request.userId().equals(jwt.getClaimAsString("userId"))
                && !administrator) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Users may only score their own candidates.");
        }
        return service.score(request);
    }
}
