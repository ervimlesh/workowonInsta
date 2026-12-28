package in.india.social.mediaupload.dto;

import java.time.Instant;

public record UploadSessionResponse(
        String uploadId,
        String mediaId,
        String uploadMode,
        String status,
        String uploadMethod,
        String uploadUrl,
        String partUrlTemplate,
        int partSizeBytes,
        long expectedSize,
        String requiredContentType,
        String requiredChecksumSha256,
        String requiredChecksumHeader,
        Instant expiresAt) {
}
