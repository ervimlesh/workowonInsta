package in.india.social.identityprofile.controller;

import java.util.List;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import in.india.social.identityprofile.business.UserDiscoveryBusiness;
import in.india.social.identityprofile.dto.DiscoverableUserResponse;

@RestController
@RequestMapping("/api/v1/identity-profile/user")
public class UserDiscoveryController {
    private final UserDiscoveryBusiness userDiscoveryBusiness;

    public UserDiscoveryController(UserDiscoveryBusiness userDiscoveryBusiness) {
        this.userDiscoveryBusiness = userDiscoveryBusiness;
    }

    @GetMapping("/discover")
    public List<DiscoverableUserResponse> discover(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "50") int limit) {
        return userDiscoveryBusiness.discover(jwt.getClaimAsString("userId"), limit);
    }

    @GetMapping("/{userId}")
    public DiscoverableUserResponse publicProfile(@PathVariable String userId) {
        return userDiscoveryBusiness.publicProfile(userId);
    }

    @GetMapping("/profiles")
    public List<DiscoverableUserResponse> publicProfiles(@RequestParam List<String> ids) {
        return userDiscoveryBusiness.publicProfiles(ids);
    }
}
