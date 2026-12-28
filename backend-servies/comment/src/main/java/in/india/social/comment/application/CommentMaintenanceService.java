package in.india.social.comment.application;

import in.india.social.comment.infrastructure.persistence.repository.CommentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentMaintenanceService {
    private static final Logger LOGGER = LoggerFactory.getLogger(CommentMaintenanceService.class);

    private final CommentRepository repository;

    public CommentMaintenanceService(CommentRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelayString = "${app.comment.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanupExpiredData() {
        int cursors = repository.cleanupExpiredCursors();
        int events = repository.cleanupPublishedOutbox();
        if (cursors + events > 0) {
            LOGGER.info("Removed {} expired comment cursors and {} published outbox events", cursors, events);
        }
    }
}
