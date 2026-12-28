package in.india.social.mediaprocessing.dto;

import java.time.Instant;

public record ProcessingJobResponse(
        String jobId,
        String mediaId,
        String jobType,
        String status,
        int attemptCount,
        Instant nextAttemptAt,
        Instant startedAt,
        Instant completedAt,
        String errorCode) {
}
