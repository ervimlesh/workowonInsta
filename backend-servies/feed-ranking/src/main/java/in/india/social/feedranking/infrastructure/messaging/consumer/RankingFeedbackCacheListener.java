package in.india.social.feedranking.infrastructure.messaging.consumer;

import in.india.social.feedranking.infrastructure.cache.RankingFeedbackCache;
import in.india.social.feedranking.infrastructure.messaging.consumer.RankingEventConsumer.FeedbackUpdated;
import in.india.social.feedranking.infrastructure.messaging.consumer.RankingEventConsumer.PreferenceUpdated;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class RankingFeedbackCacheListener {
    private final RankingFeedbackCache cache;

    public RankingFeedbackCacheListener(RankingFeedbackCache cache) {
        this.cache = cache;
    }

    @TransactionalEventListener
    public void updateAfterCommit(FeedbackUpdated event) {
        cache.update(event.userId(), event.postId(), event.delta());
    }

    @TransactionalEventListener
    public void storeAfterCommit(PreferenceUpdated event) {
        cache.storePreferences(event.userId(), event.preferences());
    }
}
