package in.india.social.mediaupload.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class OwnerIdResolver {
    public UUID resolve(String identityId) {
        if (identityId == null || identityId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is missing.");
        }
        try {
            return UUID.fromString(identityId);
        } catch (IllegalArgumentException exception) {
            return UUID.nameUUIDFromBytes(
                    ("india-first-social:media-owner:" + identityId).getBytes(StandardCharsets.UTF_8));
        }
    }
}
