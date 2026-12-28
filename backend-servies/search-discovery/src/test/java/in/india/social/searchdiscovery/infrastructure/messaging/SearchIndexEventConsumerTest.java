package in.india.social.searchdiscovery.infrastructure.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import in.india.social.searchdiscovery.application.SearchIndexingService;
import in.india.social.searchdiscovery.infrastructure.messaging.consumer.SearchIndexEventConsumer;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SearchIndexEventConsumerTest {
    @Test
    void routesPublishedPostEnvelopesToTheIndexer() throws Exception {
        SearchIndexingService indexing = mock(SearchIndexingService.class);
        SearchIndexEventConsumer consumer = new SearchIndexEventConsumer(indexing, JsonMapper.builder().build());
        UUID postId = UUID.randomUUID();

        consumer.consume("""
                {"eventId":"%s","eventType":"PostPublished",
                 "payload":{"id":"%s","authorId":"author","visibility":"PUBLIC","status":"PUBLISHED"}}
                """.formatted(UUID.randomUUID(), postId));

        verify(indexing).postPublished(org.mockito.ArgumentMatchers.argThat(
                payload -> postId.toString().equals(payload.path("id").asString())));
    }
}
