package in.india.social.identityprofile.controller;

import in.india.social.identityprofile.business.AuthBusiness;
import in.india.social.identityprofile.dto.AuthResponse;
import in.india.social.identityprofile.dto.LoginRequest;
import in.india.social.identityprofile.dto.RegisterRequest;
import in.india.social.identityprofile.dto.UpdateDisplayNameRequest;
import in.india.social.identityprofile.dto.UserProfileResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/identity-profile/auth")
public class AuthController {
    private final AuthBusiness authBusiness;

    public AuthController(AuthBusiness authBusiness) {
        this.authBusiness = authBusiness;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return authBusiness.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authBusiness.login(request);
    }

    @GetMapping("/me")
    public UserProfileResponse currentUser(@AuthenticationPrincipal Jwt jwt) {
        return authBusiness.currentUser(jwt.getClaimAsString("userId"));
    }

    @PatchMapping("/me")
    public UserProfileResponse updateDisplayName(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateDisplayNameRequest request) {
        return authBusiness.updateDisplayName(jwt.getClaimAsString("userId"), request.displayName());
    }
}
