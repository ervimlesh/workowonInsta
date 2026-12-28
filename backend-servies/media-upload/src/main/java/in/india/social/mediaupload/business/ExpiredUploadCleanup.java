package in.india.social.mediaupload.business;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ExpiredUploadCleanup {
    private static final Logger LOGGER = LoggerFactory.getLogger(ExpiredUploadCleanup.class);
    private final S3MediaUploadService uploadService;

    public ExpiredUploadCleanup(S3MediaUploadService uploadService) {
        this.uploadService = uploadService;
    }

    @Scheduled(fixedDelayString = "${app.media.cleanup-interval-ms:60000}")
    public void cleanup() {
        try {
            uploadService.cleanExpiredSessions();
        } catch (RuntimeException exception) {
            LOGGER.error("Could not clean expired media upload sessions; they will be retried", exception);
            throw exception;
        }
    }
}
