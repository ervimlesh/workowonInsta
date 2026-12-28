package in.india.social.likereaction.infrastructure.cache;

import in.india.social.likereaction.application.ReactionCommandService.CounterChanged;
import in.india.social.likereaction.infrastructure.persistence.repository.ReactionRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class ReactionCounterCacheListener {
    private final ReactionRepository repository;
    private final ReactionSummaryCache cache;

    public ReactionCounterCacheListener(ReactionRepository repository, ReactionSummaryCache cache) {
        this.repository = repository;
        this.cache = cache;
    }

    @TransactionalEventListener
    public void refreshAfterCommit(CounterChanged event) {
        cache.put(repository.findSummary(event.postId()));
    }
}
