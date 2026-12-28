package in.india.social.feedranking.infrastructure.messaging.consumer;

import in.india.social.feedranking.infrastructure.cache.RankingFeedbackCache;
import in.india.social.feedranking.infrastructure.cache.RankingFeedbackCache.UserPreferences;
import in.india.social.feedranking.infrastructure.persistence.repository.RankingRepository;
import in.india.social.feedranking.security.RankingUserIds;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class RankingEventConsumer {
    private static final Logger LOGGER = LoggerFactory.getLogger(RankingEventConsumer.class);
    private final RankingRepository repository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    public RankingEventConsumer(
            RankingRepository repository,
            ObjectMapper objectMapper,
            ApplicationEventPublisher eventPublisher) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.eventPublisher = eventPublisher;
    }

    @KafkaListener(topics = {
            "${app.messaging.feed-topic:feed.events}",
            "${app.messaging.reaction-topic:reaction.events}",
            "${app.messaging.content-topic:content.events}",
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
            case "FeedImpression" -> recordImpressions(payload);
            case "ReactionCreated" -> recordReaction(payload, false);
            case "ReactionRemoved" -> recordReaction(payload, true);
            case "UserPreferenceUpdated" -> {
                JsonNode preferences = payload.path("preferences").isObject()
                        ? payload.path("preferences")
                        : payload;
                boolean localityConsent = preferences.path("coarseLocalityOptIn").booleanValue();
                String localityCode = localityConsent ? normalizedCode(preferences.path("localityCode").asString(null), 16) : null;
                eventPublisher.publishEvent(new PreferenceUpdated(
                        RankingUserIds.fromIdentityId(requiredText(payload, "userId")),
                        new UserPreferences(
                                stringValues(preferences.path("languages"), 20, 32),
                                stringValues(preferences.path("topics"), 30, 64),
                                localityCode)));
            }
            case "PostPublished" -> LOGGER.debug("Observed published post event {}", eventId);
            default -> LOGGER.debug("Ignoring unrelated ranking event type {}", eventType);
        }
    }

    private void recordImpressions(JsonNode payload) {
        UUID userId = RankingUserIds.fromIdentityId(requiredText(payload, "userId"));
        Instant eventAt = optionalInstant(payload.path("observedAt").asString(null));
        for (JsonNode post : payload.path("postIds")) {
            UUID postId = UUID.fromString(post.asString());
            repository.recordFeedback(userId, postId, "IMPRESSION", eventAt);
            eventPublisher.publishEvent(new FeedbackUpdated(userId, postId, -0.01));
        }
    }

    private void recordReaction(JsonNode payload, boolean removed) {
        UUID userId = RankingUserIds.fromIdentityId(requiredText(payload, "userId"));
        UUID postId = UUID.fromString(requiredText(payload, "postId"));
        String reactionType = payload.path("reactionType").asString("REACTION").toUpperCase(java.util.Locale.ROOT);
        String feedbackType = removed ? "REACTION_REMOVED" : reactionType;
        repository.recordFeedback(userId, postId, feedbackType, optionalInstant(payload.path("eventAt").asString(null)));
        double magnitude = switch (reactionType) {
            case "LIKE" -> 0.25;
            case "SAVE" -> 0.4;
            case "SHARE" -> 0.5;
            case "HIDE", "REPORT" -> 1;
            default -> 0;
        };
        double signal = reactionType.equals("HIDE") || reactionType.equals("REPORT") ? -magnitude : magnitude;
        eventPublisher.publishEvent(new FeedbackUpdated(userId, postId, removed ? -signal : signal));
    }

    private Instant optionalInstant(String value) {
        return value == null || value.isBlank() ? Instant.now() : Instant.parse(value);
    }

    private java.util.List<String> stringValues(JsonNode values, int maximum, int maxLength) {
        if (!values.isArray()) {
            return java.util.List.of();
        }
        java.util.LinkedHashSet<String> normalized = new java.util.LinkedHashSet<>();
        for (JsonNode value : values) {
            String text = value.asString(null);
            if (text != null && !text.isBlank() && text.length() <= maxLength && normalized.size() < maximum) {
                normalized.add(text.trim().toLowerCase(java.util.Locale.ROOT));
            }
        }
        return java.util.List.copyOf(normalized);
    }

    private String normalizedCode(String value, int maxLength) {
        if (value == null || !value.matches("[A-Za-z0-9_-]{1," + maxLength + "}")) {
            return null;
        }
        return value.toUpperCase(java.util.Locale.ROOT);
    }

    private String requiredText(JsonNode node, String field) {
        String value = node.path(field).asString(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Event field '" + field + "' is required.");
        }
        return value;
    }

    public record FeedbackUpdated(UUID userId, UUID postId, double delta) {
    }

    public record PreferenceUpdated(UUID userId, UserPreferences preferences) {
    }
}
