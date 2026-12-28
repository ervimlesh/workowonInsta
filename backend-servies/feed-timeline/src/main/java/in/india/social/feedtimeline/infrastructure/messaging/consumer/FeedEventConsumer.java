package in.india.social.feedtimeline.infrastructure.messaging.consumer;

import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import in.india.social.feedtimeline.security.FeedUserIds;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class FeedEventConsumer {
    private static final Logger LOGGER = LoggerFactory.getLogger(FeedEventConsumer.class);

    private final FeedRepository repository;
    private final ObjectMapper objectMapper;
    private final int highFollowerThreshold;
    private final int ttlDays;

    public FeedEventConsumer(
            FeedRepository repository,
            ObjectMapper objectMapper,
            @Value("${app.feed.high-follower-threshold:10000}") int highFollowerThreshold,
            @Value("${app.feed.entry-ttl-days:90}") int ttlDays) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.highFollowerThreshold = Math.max(1, highFollowerThreshold);
        this.ttlDays = Math.max(1, ttlDays);
    }

    @KafkaListener(topics = {
            "${app.messaging.content-topic:content.events}",
            "${app.messaging.social-topic:social.events}",
            "${app.messaging.identity-topic:identity.events}"
    })
    @Transactional
    public void consume(String message) throws JacksonException {
        JsonNode event = objectMapper.readTree(message);
        UUID eventId = UUID.fromString(requiredText(event, "eventId"));
        if (!repository.beginEvent(eventId)) {
            return;
        }
        String eventType = requiredText(event, "eventType");
        JsonNode payload = event.path("payload");
        switch (eventType) {
            case "PostPublished" -> publishPost(payload);
            case "PostDeleted" -> repository.deletePost(UUID.fromString(firstText(payload, "postId", "id")));
            case "FollowCreated" -> repository.createFollow(
                    userId(payload, "followerId"),
                    userId(payload, "followeeId"),
                    highFollowerThreshold,
                    ttlDays);
            case "FollowRemoved" -> repository.removeFollow(
                    userId(payload, "followerId"),
                    userId(payload, "followeeId"));
            case "UserBlocked" -> repository.block(
                    userId(payload, "blockerId"),
                    userId(payload, "blockedId"));
            case "UserUnblocked" -> repository.unblock(
                    userId(payload, "blockerId"),
                    userId(payload, "blockedId"));
            case "PrivacyChanged" -> updatePrivacy(payload);
            default -> LOGGER.debug("Ignoring unrelated feed event type {}", eventType);
        }
    }

    private void publishPost(JsonNode payload) {
        UUID postId = UUID.fromString(firstText(payload, "id", "postId"));
        UUID authorId = FeedUserIds.fromIdentityId(requiredText(payload, "authorId"));
        Instant publishedAt = Instant.parse(requiredText(payload, "publishedAt"));
        repository.publishPost(postId, authorId, publishedAt);
        repository.fanoutPublishedPost(postId, authorId, publishedAt, highFollowerThreshold, ttlDays);
    }

    private void updatePrivacy(JsonNode payload) {
        JsonNode privateAccount = payload.path("privateAccount");
        if (!privateAccount.isBoolean()) {
            throw new IllegalArgumentException("Privacy event must include a boolean privateAccount value.");
        }
        repository.updatePrivacy(userId(payload, "userId"), privateAccount.booleanValue());
    }

    private UUID userId(JsonNode payload, String field) {
        return FeedUserIds.fromIdentityId(requiredText(payload, field));
    }

    private String firstText(JsonNode payload, String first, String second) {
        String value = payload.path(first).asString(null);
        return value == null || value.isBlank() ? requiredText(payload, second) : value;
    }

    private String requiredText(JsonNode node, String field) {
        String value = node.path(field).asString(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Event field '" + field + "' is required.");
        }
        return value;
    }
}
