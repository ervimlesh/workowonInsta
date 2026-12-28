package in.india.social.searchdiscovery.infrastructure.messaging.consumer;

import in.india.social.searchdiscovery.application.SearchIndexingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class SearchIndexEventConsumer {
    private static final Logger LOGGER = LoggerFactory.getLogger(SearchIndexEventConsumer.class);

    private final SearchIndexingService indexingService;
    private final ObjectMapper objectMapper;

    public SearchIndexEventConsumer(SearchIndexingService indexingService, ObjectMapper objectMapper) {
        this.indexingService = indexingService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.messaging.index-topics}")
    public void consume(String message) throws JacksonException {
        JsonNode event = objectMapper.readTree(message);
        String eventType = requiredText(event, "eventType");
        JsonNode payload = event.path("payload");
        switch (eventType) {
            case "ProfileUpdated" -> indexingService.profileUpdated(payload);
            case "PrivacyChanged" -> indexingService.privacyChanged(payload);
            case "PostPublished", "PostUpdated" -> indexingService.postPublished(payload);
            case "PostDeleted", "PostRejected", "PostRemoved" -> indexingService.postDeleted(payload);
            case "UserBlocked", "UserUnblocked" -> indexingService.userBlocked(payload);
            case "HashtagResolved", "TopicUpdated" -> indexingService.hashtagResolved(payload);
            case "CommunityUpdated" -> indexingService.communityUpdated(payload);
            case "CommunityDeleted" -> indexingService.communityDeleted(payload);
            default -> LOGGER.debug("Ignoring unrelated search index event type {}", eventType);
        }
    }

    private String requiredText(JsonNode node, String field) {
        String value = node.path(field).asString(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Event field '" + field + "' is required.");
        }
        return value;
    }
}
