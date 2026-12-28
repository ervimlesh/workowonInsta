package in.india.social.feedtimeline.infrastructure.messaging;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.feedtimeline.infrastructure.messaging.consumer.FeedEventConsumer;
import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.mockito.Mockito.mock;

class FeedEventConsumerTest {
    @Test
    void publishedPostIsIdempotentlyProjectedAndFannedOut() throws Exception {
        FeedRepository repository = mock(FeedRepository.class);
        FeedEventConsumer consumer = new FeedEventConsumer(repository, JsonMapper.builder().build(), 1000, 90);
        UUID eventId = UUID.randomUUID();
        UUID postId = UUID.randomUUID();
        UUID authorId = UUID.randomUUID();
        Instant publishedAt = Instant.parse("2026-01-01T00:00:00Z");
        when(repository.beginEvent(eventId)).thenReturn(true);

        consumer.consume("""
                {"eventId":"%s","aggregateId":"%s","eventType":"PostPublished",
                 "payload":{"id":"%s","authorId":"%s","publishedAt":"%s"}}
                """.formatted(eventId, postId, postId, authorId, publishedAt));

        verify(repository).publishPost(postId, authorId, publishedAt);
        verify(repository).fanoutPublishedPost(postId, authorId, publishedAt, 1000, 90);
    }
}
