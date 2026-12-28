package in.india.social.mediaprocessing.domain;

import java.time.Instant;
import java.util.UUID;

public record ProcessingJob(
        UUID id,
        UUID mediaId,
        String jobType,
        String status,
        int attemptCount,
        String sourceBucket,
        String sourceKey,
        String mimeType,
        long sourceSizeBytes,
        String checksumSha256,
        Instant nextAttemptAt,
        Instant startedAt,
        Instant completedAt,
        String errorCode) {
}
