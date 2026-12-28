package in.india.social.stories.security;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CallerIdentity {
    public UUID userId(Jwt jwt) {
        if (jwt == null || jwt.getClaimAsString("userId") == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "JWT userId claim is required.");
        }
        try {
            return UUID.fromString(jwt.getClaimAsString("userId"));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "JWT userId claim must be a UUID.");
        }
    }

    public String bearer(Jwt jwt) {
        if (jwt == null || jwt.getTokenValue() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bearer JWT is required.");
        }
        return "Bearer " + jwt.getTokenValue();
    }
}
