package in.india.social.likereaction.application;

import in.india.social.likereaction.infrastructure.persistence.repository.ReactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReactionMaintenanceService {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReactionMaintenanceService.class);
    private final ReactionRepository repository;

    public ReactionMaintenanceService(ReactionRepository repository) {
        this.repository = repository;
    }

    @Scheduled(fixedDelayString = "${app.reaction.counter-reconcile-ms:300000}")
    @Transactional
    public void reconcileCounters() {
        int affected = repository.reconcileCounters();
        if (affected > 0) {
            LOGGER.info("Reconciled reaction counters for {} posts", affected);
        }
    }

    @Scheduled(fixedDelayString = "${app.reaction.cleanup-interval-ms:3600000}")
    @Transactional
    public void cleanExpiredRecords() {
        int removed = repository.cleanupExpired();
        if (removed > 0) {
            LOGGER.info("Removed {} expired reaction outbox rows", removed);
        }
    }
}
