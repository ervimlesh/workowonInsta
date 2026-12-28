package in.india.social.comment.domain;

import java.util.Base64;
import java.security.SecureRandom;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CommentCursorCodec {
    private final SecureRandom random = new SecureRandom();

    public String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public void validate(String token) {
        try {
            if (token == null || token.length() > 512 || Base64.getUrlDecoder().decode(token).length != 32) {
                throw new IllegalArgumentException("Invalid cursor.");
            }
        } catch (IllegalArgumentException exception) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Comment cursor is invalid or expired.", exception);
        }
    }
}
