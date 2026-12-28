package in.india.social.mediaprocessing.domain;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class MediaProcessingPolicy {
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/gif");
    private static final Set<String> SUPPORTED_TYPES = Set.of("image/jpeg", "image/png", "image/gif", "video/mp4");

    private final long maximumSourceBytes;

    public MediaProcessingPolicy(
            @Value("${app.processing.max-source-size-bytes:5368709120}") long maximumSourceBytes) {
        if (maximumSourceBytes < 1) {
            throw new IllegalArgumentException("Maximum source size must be positive.");
        }
        this.maximumSourceBytes = maximumSourceBytes;
    }

    public String jobType(String mimeType) {
        String normalized = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        if (!SUPPORTED_TYPES.contains(normalized)) {
            throw new ProcessingException("UNSUPPORTED_MEDIA_TYPE", "Media type is not supported.", true);
        }
        return IMAGE_TYPES.contains(normalized) ? "IMAGE" : "VIDEO";
    }

    public void validateUploadEvent(
            UUID mediaId,
            UUID ownerId,
            String bucket,
            String objectKey,
            String mimeType,
            long sizeBytes,
            String checksumSha256) {
        if (mediaId == null || ownerId == null || bucket == null || bucket.isBlank()
                || objectKey == null || objectKey.isBlank() || objectKey.length() > 1024
                || objectKey.contains("..") || objectKey.startsWith("/")
                || !objectKey.equals(ownerId + "/" + mediaId)
                || sizeBytes < 1 || sizeBytes > maximumSourceBytes
                || checksumSha256 == null || !checksumSha256.matches("(?i)^[a-f0-9]{64}$")) {
            throw new ProcessingException("INVALID_UPLOAD_EVENT", "Upload event metadata is invalid.", true);
        }
        jobType(mimeType);
    }
}
