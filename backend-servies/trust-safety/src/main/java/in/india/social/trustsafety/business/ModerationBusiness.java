package in.india.social.trustsafety.business;

import in.india.social.trustsafety.repository.ModerationRepository;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ModerationBusiness {
    private static final Pattern USER_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern REPEATED_CHARACTER = Pattern.compile("(.)\\1{15,}", Pattern.DOTALL);
    private static final Pattern URL = Pattern.compile("https?://\\S+", Pattern.CASE_INSENSITIVE);
    private final ModerationRepository repository;

    public ModerationBusiness(ModerationRepository repository) {
        this.repository = repository;
    }

    public ModerationResponse check(ModerationRequest request) {
        if (!USER_ID.matcher(request.authorId()).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid author ID.");
        }
        final UUID postId;
        try {
            postId = UUID.fromString(request.postId());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid post ID.", exception);
        }
        if (request.caption() == null || request.caption().isBlank() || request.caption().length() > 5000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Caption is empty or too long.");
        }

        long urlCount = URL.matcher(request.caption()).results().count();
        boolean repetitive = REPEATED_CHARACTER.matcher(request.caption()).find();
        boolean approved = urlCount < 5 && !repetitive;
        String reason = approved ? "AUTO_APPROVED_BASIC_RULES"
                : repetitive ? "REPETITIVE_SPAM" : "EXCESSIVE_LINKS";
        String decisionId = UUID.randomUUID().toString();
        repository.save(
                decisionId,
                postId.toString(),
                request.authorId(),
                approved ? "APPROVED" : "REJECTED",
                reason,
                sha256(request.caption()));
        return new ModerationResponse(approved, decisionId, reason);
    }

    private String sha256(String content) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    public record ModerationRequest(
            @NotBlank @Size(max = 64) String authorId,
            @NotBlank String postId,
            @NotBlank @Size(max = 5000) String caption,
            @Size(max = 100) List<@Size(max = 64) String> hashtags) {
    }

    public record ModerationResponse(boolean approved, String decisionId, String reason) {
    }
}
