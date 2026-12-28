package in.india.social.likereaction.application;

import in.india.social.likereaction.controller.response.ReactionResponse;
import in.india.social.likereaction.domain.ReactionException;
import in.india.social.likereaction.domain.ReactionType;
import in.india.social.likereaction.infrastructure.persistence.repository.ReactionRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReactionCommandService {
    private final ReactionRepository repository;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public ReactionCommandService(
            ReactionRepository repository,
            ObjectMapper objectMapper,
            ApplicationEventPublisher events) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Transactional
    public ReactionResponse setReaction(
            UUID userId,
            UUID postId,
            String externalUserId,
            ReactionType reactionType,
            String idempotencyKey,
            String requestHash) {
        ReactionService.StoredCommand replay = existingCommand(userId, idempotencyKey, requestHash);
        if (replay != null) {
            if (!"PUT".equals(replay.operation()) || replay.reaction() == null) {
                throw new ReactionException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another command.");
            }
            return replay.reaction();
        }
        ReactionRepository.MutationResult result =
                repository.setReaction(userId, postId, externalUserId, reactionType);
        if (result.changed()) {
            String eventType = result.previous() == null ? "ReactionCreated" : "ReactionUpdated";
            recordEvent(postId, externalUserId, eventType, result.previous(), result.current());
            events.publishEvent(new CounterChanged(postId));
        }
        storeCommand(userId, idempotencyKey, requestHash, new ReactionService.StoredCommand("PUT", result.response()));
        return result.response();
    }

    @Transactional
    public void removeReaction(
            UUID userId,
            UUID postId,
            String externalUserId,
            String idempotencyKey,
            String requestHash) {
        ReactionService.StoredCommand replay = existingCommand(userId, idempotencyKey, requestHash);
        if (replay != null) {
            if (!"DELETE".equals(replay.operation())) {
                throw new ReactionException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another command.");
            }
            return;
        }
        ReactionType previous = repository.removeReaction(userId, postId).orElse(null);
        if (previous != null) {
            recordEvent(postId, externalUserId, "ReactionRemoved", previous, null);
            events.publishEvent(new CounterChanged(postId));
        }
        storeCommand(userId, idempotencyKey, requestHash, new ReactionService.StoredCommand("DELETE", null));
    }

    private ReactionService.StoredCommand existingCommand(UUID userId, String key, String requestHash) {
        ReactionRepository.CommandRecord stored = repository.findCommand(userId, key).orElse(null);
        if (stored == null) {
            return null;
        }
        if (!java.security.MessageDigest.isEqual(
                stored.requestHash().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                requestHash.getBytes(java.nio.charset.StandardCharsets.US_ASCII))) {
            throw new ReactionException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another command.");
        }
        try {
            return objectMapper.readValue(stored.responseJson(), ReactionService.StoredCommand.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored idempotency result is invalid.", exception);
        }
    }

    private void storeCommand(
            UUID userId,
            String key,
            String requestHash,
            ReactionService.StoredCommand command) {
        try {
            repository.storeCommand(userId, key, requestHash, objectMapper.writeValueAsString(command));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Reaction idempotency result could not be serialized.", exception);
        }
    }

    private void recordEvent(
            UUID postId,
            String externalUserId,
            String eventType,
            ReactionType previous,
            ReactionType current) {
        UUID eventId = UUID.randomUUID();
        Map<String, Object> payload = Map.of(
                "userId", externalUserId,
                "postId", postId.toString(),
                "reactionType", current == null ? previous.name() : current.name(),
                "previousReactionType", previous == null ? "" : previous.name(),
                "eventAt", java.time.Instant.now().toString());
        try {
            repository.recordEvent(eventId, postId, eventType, objectMapper.writeValueAsString(payload));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Reaction event could not be serialized.", exception);
        }
    }

    public record CounterChanged(UUID postId) {
    }
}
