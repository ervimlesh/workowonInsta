package in.india.social.reelsshortvideo.security;

import in.india.social.reelsshortvideo.domain.ShortVideoException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CallerIdentity {
    public UUID requiredUserId(Jwt jwt) {
        UUID id = optionalUserId(jwt);
        if (id == null) {
            throw new ShortVideoException(HttpStatus.UNAUTHORIZED, "JWT userId claim is required.");
        }
        return id;
    }

    public UUID optionalUserId(Jwt jwt) {
        if (jwt == null) {
            return null;
        }
        String claim = jwt.getClaimAsString("userId");
        if (claim == null || claim.isBlank()) {
            throw new ShortVideoException(HttpStatus.UNAUTHORIZED, "JWT userId claim is missing.");
        }
        try {
            return UUID.fromString(claim);
        } catch (IllegalArgumentException exception) {
            throw new ShortVideoException(HttpStatus.UNAUTHORIZED, "JWT userId claim must be a UUID.", exception);
        }
    }
}
