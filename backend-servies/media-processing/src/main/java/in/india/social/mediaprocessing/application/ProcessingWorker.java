package in.india.social.mediaprocessing.application;

import in.india.social.mediaprocessing.domain.ProcessingException;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.domain.ProcessingResult;
import in.india.social.mediaprocessing.repository.ProcessingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ProcessingWorker {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProcessingWorker.class);
    private final ProcessingRepository repository;
    private final MediaProcessingEngine engine;
    private final int maxAttempts;
    private final int leaseSeconds;
    private final String renditionBucket;

    public ProcessingWorker(
            ProcessingRepository repository,
            MediaProcessingEngine engine,
            @Value("${app.processing.max-attempts:5}") int maxAttempts,
            @Value("${app.processing.worker-lease-seconds:7200}") int leaseSeconds,
            @Value("${app.s3.rendition-bucket:}") String renditionBucket) {
        if (maxAttempts < 1 || leaseSeconds < 1) {
            throw new IllegalArgumentException("Processing retry limit and worker lease must be positive.");
        }
        this.repository = repository;
        this.engine = engine;
        this.maxAttempts = maxAttempts;
        this.leaseSeconds = leaseSeconds;
        this.renditionBucket = renditionBucket;
    }

    @Scheduled(fixedDelayString = "${app.processing.poll-interval-ms:1000}")
    public void processOneDueJob() {
        repository.claimNextJob().ifPresent(this::process);
    }

    @Scheduled(fixedDelayString = "${app.processing.recovery-interval-ms:60000}")
    public void recoverStaleJobs() {
        int recovered = repository.recoverStaleJobs(leaseSeconds, maxAttempts);
        if (recovered > 0) {
            LOGGER.warn("Recovered {} stale media processing jobs", recovered);
        }
    }

    private void process(ProcessingJob job) {
        final ProcessingResult result;
        try {
            result = engine.process(job);
        } catch (ProcessingException exception) {
            LOGGER.warn(
                    "Media job {} failed with {} (permanent={}); message: {}",
                    job.id(), exception.errorCode(), exception.permanent(), exception.getMessage(), exception);
            if (exception.permanent()) {
                repository.fail(job, exception.errorCode(), exception.getMessage());
            } else {
                repository.retryOrFail(job, exception.errorCode(), exception.getMessage(), maxAttempts);
            }
            return;
        }
        try {
            repository.complete(job, result, renditionBucket);
        } catch (RuntimeException exception) {
            try {
                engine.discard(result, job);
            } catch (RuntimeException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
        LOGGER.info("Media job {} completed with {} variants", job.id(), result.variants().size());
    }
}
