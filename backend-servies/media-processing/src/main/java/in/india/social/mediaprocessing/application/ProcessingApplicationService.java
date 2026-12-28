package in.india.social.mediaprocessing.application;

import in.india.social.mediaprocessing.dto.ProcessingJobResponse;
import in.india.social.mediaprocessing.dto.RetryJobResponse;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.repository.ProcessingRepository;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProcessingApplicationService {
    private final ProcessingRepository repository;

    public ProcessingApplicationService(ProcessingRepository repository) {
        this.repository = repository;
    }

    public ProcessingJobResponse status(UUID jobId) {
        return repository.findById(jobId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Processing job not found."));
    }

    public RetryJobResponse retry(UUID mediaId) {
        ProcessingRepository.RetryResult result = repository.retry(mediaId);
        return new RetryJobResponse(result.jobId().toString(), result.status());
    }

    private ProcessingJobResponse toResponse(ProcessingJob job) {
        return new ProcessingJobResponse(
                job.id().toString(),
                job.mediaId().toString(),
                job.jobType(),
                job.status(),
                job.attemptCount(),
                job.nextAttemptAt(),
                job.startedAt(),
                job.completedAt(),
                job.errorCode());
    }
}
