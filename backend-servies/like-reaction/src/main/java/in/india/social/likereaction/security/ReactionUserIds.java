package in.india.social.likereaction.security;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class ReactionUserIds {
    private ReactionUserIds() {
    }

    public static UUID fromIdentityId(String identityId) {
        if (identityId == null || identityId.isBlank()) {
            throw new IllegalArgumentException("Identity user ID is required.");
        }
        try {
            return UUID.fromString(identityId);
        } catch (IllegalArgumentException exception) {
            return UUID.nameUUIDFromBytes(
                    ("india-first-social:user:" + identityId).getBytes(StandardCharsets.UTF_8));
        }
    }
}
