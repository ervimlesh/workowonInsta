package in.india.social.mediaupload.dto;

import java.time.Instant;

public record MediaStatusResponse(
        String mediaId,
        String status,
        String scanStatus,
        String lifecycleStatus,
        String mimeType,
        long sizeBytes,
        String checksumSha256,
        Instant createdAt) {
}
