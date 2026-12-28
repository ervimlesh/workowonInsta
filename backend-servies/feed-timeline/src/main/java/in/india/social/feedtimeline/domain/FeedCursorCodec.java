package in.india.social.feedtimeline.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import org.springframework.stereotype.Component;

@Component
public class FeedCursorCodec {
    private final SecureRandom secureRandom = new SecureRandom();

    public String newToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public void validate(String token) {
        try {
            if (token == null || token.length() > 512) {
                throw new IllegalArgumentException("Cursor is invalid.");
            }
            byte[] decoded = Base64.getUrlDecoder().decode(token);
            if (decoded.length != 32) {
                throw new IllegalArgumentException("Cursor is invalid.");
            }
        } catch (IllegalArgumentException exception) {
            throw new FeedException(org.springframework.http.HttpStatus.BAD_REQUEST, "Cursor is invalid or expired.", exception);
        }
    }

    public String hash(String token) {
        try {
            return java.util.HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

}
