package in.india.social.feedranking.infrastructure.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository;
import in.india.social.feedranking.infrastructure.messaging.consumer.RankingEventConsumer;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;

class RankingEventConsumerTest {
    @Test
    void feedImpressionIsRecordedAndConvertedToOnlineFeedback() throws Exception {
        RankingRepository repository = mock(RankingRepository.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        RankingEventConsumer consumer = new RankingEventConsumer(repository, JsonMapper.builder().build(), events);
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        Instant observedAt = Instant.parse("2026-01-01T00:00:00Z");
        when(repository.beginEvent(eventId)).thenReturn(true);

        consumer.consume("""
                {"eventId":"%s","aggregateId":"%s","eventType":"FeedImpression",
                 "payload":{"userId":"%s","postIds":["%s"],"observedAt":"%s"}}
                """.formatted(eventId, userId, userId, postId, observedAt));

        verify(repository).recordFeedback(userId, postId, "IMPRESSION", observedAt);
        verify(events).publishEvent(new RankingEventConsumer.FeedbackUpdated(userId, postId, -0.01));
    }
}
