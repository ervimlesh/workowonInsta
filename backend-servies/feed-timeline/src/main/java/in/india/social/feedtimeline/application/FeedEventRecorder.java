package in.india.social.feedtimeline.application;

import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class FeedEventRecorder {
    private final FeedRepository repository;
    private final ObjectMapper objectMapper;

    public FeedEventRecorder(FeedRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void recordCursorAndImpression(
            UUID userId,
            String tokenHash,
            in.india.social.feedtimeline.domain.FeedCursor cursor,
            List<String> postIds) {
        repository.recordCursor(userId, tokenHash, cursor);
        recordImpression(userId, postIds);
    }

    @Transactional
    public void recordImpression(UUID userId, List<String> postIds) {
        if (postIds.isEmpty()) {
            return;
        }
        UUID eventId = UUID.randomUUID();
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "userId", userId.toString(),
                    "postIds", postIds,
                    "observedAt", Instant.now().toString()));
            repository.enqueueImpression(userId, eventId, payload);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Feed impression event could not be serialized.", exception);
        }
    }
}
