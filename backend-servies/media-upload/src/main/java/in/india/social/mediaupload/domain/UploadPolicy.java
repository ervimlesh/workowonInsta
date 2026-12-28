package in.india.social.mediaupload.domain;

import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UploadPolicy {
    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "video/mp4");

    private final long maximumBytes;
    private final long multipartThresholdBytes;

    public UploadPolicy(
            @org.springframework.beans.factory.annotation.Value("${app.media.max-size-bytes:5368709120}") long maximumBytes,
            @org.springframework.beans.factory.annotation.Value("${app.media.multipart-threshold-bytes:104857600}") long multipartThresholdBytes) {
        if (maximumBytes < 1 || multipartThresholdBytes < 5L * 1024 * 1024) {
            throw new IllegalArgumentException("Upload size limits must be positive and multipart parts must be at least 5 MiB.");
        }
        this.maximumBytes = maximumBytes;
        this.multipartThresholdBytes = multipartThresholdBytes;
    }

    public Selection validate(String mimeType, long expectedSize, String checksumSha256, String requestedMode) {
        String normalizedType = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME_TYPES.contains(normalizedType)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type.");
        }
        if (expectedSize < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload size must be greater than zero.");
        }
        if (expectedSize > maximumBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Upload exceeds the configured size limit.");
        }
        if (checksumSha256 == null || !checksumSha256.matches("(?i)^[a-f0-9]{64}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A SHA-256 checksum is required.");
        }

        String mode = requestedMode == null || requestedMode.isBlank()
                ? "AUTO"
                : requestedMode.toUpperCase(Locale.ROOT);
        boolean multipart = switch (mode) {
            case "AUTO" -> expectedSize >= multipartThresholdBytes;
            case "SIMPLE" -> false;
            case "MULTIPART" -> true;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Upload mode must be AUTO, SIMPLE, or MULTIPART.");
        };
        if (!multipart && expectedSize > 5L * 1024 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Uploads larger than 5 GiB require multipart mode.");
        }
        return new Selection(normalizedType, checksumSha256.toLowerCase(Locale.ROOT), multipart ? "MULTIPART" : "SIMPLE");
    }

    public record Selection(String mimeType, String checksumSha256, String uploadMode) {
    }
}
