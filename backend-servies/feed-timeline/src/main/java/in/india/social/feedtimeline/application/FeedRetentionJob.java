package in.india.social.feedtimeline.application;

import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class FeedRetentionJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(FeedRetentionJob.class);
    private final FeedRepository repository;
    private final int retentionDays;

    public FeedRetentionJob(
            FeedRepository repository,
            @Value("${app.feed.entry-ttl-days:90}") int retentionDays) {
        this.repository = repository;
        this.retentionDays = Math.max(1, retentionDays);
    }

    @Scheduled(cron = "${app.feed.cleanup-cron:0 0 4 * * *}", zone = "UTC")
    public void cleanExpiredFeedData() {
        int removed = repository.cleanupExpired(retentionDays);
        if (removed > 0) {
            LOGGER.info("Removed {} expired feed rows", removed);
        }
    }
}
