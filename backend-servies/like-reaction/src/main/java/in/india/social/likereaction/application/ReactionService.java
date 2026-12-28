package in.india.social.likereaction.application;

import in.india.social.likereaction.controller.response.ReactionResponse;
import in.india.social.likereaction.controller.response.ReactionSummaryResponse;
import in.india.social.likereaction.controller.response.ReactionTypeResponse;
import in.india.social.likereaction.domain.ReactionException;
import in.india.social.likereaction.domain.ReactionType;
import in.india.social.likereaction.infrastructure.cache.ReactionRateLimiter;
import in.india.social.likereaction.infrastructure.cache.ReactionSummaryCache;
import in.india.social.likereaction.infrastructure.client.ContentPostClient;
import in.india.social.likereaction.infrastructure.persistence.repository.ReactionRepository;
import in.india.social.likereaction.security.ReactionUserIds;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ReactionService {
    private final ReactionRepository repository;
    private final ReactionSummaryCache cache;
    private final ReactionCommandService commandService;
    private final ReactionRateLimiter rateLimiter;
    private final ContentPostClient contentClient;
    private final ObjectMapper objectMapper;

    public ReactionService(
            ReactionRepository repository,
            ReactionSummaryCache cache,
            ReactionCommandService commandService,
            ReactionRateLimiter rateLimiter,
            ContentPostClient contentClient,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.cache = cache;
        this.commandService = commandService;
        this.rateLimiter = rateLimiter;
        this.contentClient = contentClient;
        this.objectMapper = objectMapper;
    }

    public ReactionResponse setReaction(
            String identityId,
            String postId,
            String reactionType,
            String idempotencyKey,
            String bearerToken) {
        UUID userUuid = userId(identityId);
        UUID postUuid = postUuid(postId);
        ReactionType parsedType = ReactionType.parse(reactionType);
        validateIdempotencyKey(idempotencyKey);
        String requestHash = requestHash("PUT", postUuid, parsedType.name());
        Optional<ReactionRepository.CommandRecord> stored = repository.findCommand(userUuid, idempotencyKey);
        if (stored.isPresent()) {
            return replay(stored.get(), requestHash).reaction();
        }
        contentClient.requireVisiblePublishedPost(postUuid.toString(), bearerToken);
        rateLimiter.requireAllowed(userUuid, postUuid);
        return commandService.setReaction(
                userUuid, postUuid, identityId, parsedType, idempotencyKey, requestHash);
    }

    public void removeReaction(String identityId, String postId, String idempotencyKey, String bearerToken) {
        UUID userUuid = userId(identityId);
        UUID postUuid = postUuid(postId);
        validateIdempotencyKey(idempotencyKey);
        String requestHash = requestHash("DELETE", postUuid, "");
        Optional<ReactionRepository.CommandRecord> stored = repository.findCommand(userUuid, idempotencyKey);
        if (stored.isPresent()) {
            replay(stored.get(), requestHash);
            return;
        }
        contentClient.requireVisiblePublishedPost(postUuid.toString(), bearerToken);
        rateLimiter.requireAllowed(userUuid, postUuid);
        commandService.removeReaction(userUuid, postUuid, identityId, idempotencyKey, requestHash);
    }

    public ReactionSummaryResponse summary(String postId, String bearerToken) {
        UUID postUuid = postUuid(postId);
        contentClient.requireVisiblePublishedPost(postUuid.toString(), bearerToken);
        return cache.get(postUuid.toString()).orElseGet(() -> {
            ReactionSummaryResponse summary = repository.findSummary(postUuid);
            cache.put(summary);
            return summary;
        });
    }

    public Optional<ReactionResponse> myReaction(
            String identityId,
            String postId,
            String bearerToken) {
        UUID postUuid = postUuid(postId);
        contentClient.requireVisiblePublishedPost(postUuid.toString(), bearerToken);
        return repository.findUserReaction(userId(identityId), postUuid, identityId);
    }

    public java.util.List<ReactionTypeResponse> reactionTypes() {
        return repository.activeReactionTypes().stream()
                .map(entry -> new ReactionTypeResponse(entry.reactionType(), entry.displayName()))
                .toList();
    }

    private StoredCommand replay(ReactionRepository.CommandRecord stored, String requestHash) {
        if (!MessageDigest.isEqual(
                stored.requestHash().getBytes(StandardCharsets.US_ASCII),
                requestHash.getBytes(StandardCharsets.US_ASCII))) {
            throw new ReactionException(HttpStatus.CONFLICT, "Idempotency-Key was already used for another command.");
        }
        try {
            return objectMapper.readValue(stored.responseJson(), StoredCommand.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored idempotency result is invalid.", exception);
        }
    }

    private UUID userId(String identityId) {
        try {
            return ReactionUserIds.fromIdentityId(identityId);
        } catch (IllegalArgumentException exception) {
            throw new ReactionException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is missing.", exception);
        }
    }

    private UUID postUuid(String postId) {
        try {
            return UUID.fromString(postId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ReactionException(HttpStatus.BAD_REQUEST, "postId must be a UUID.", exception);
        }
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9._:-]{8,128}")) {
            throw new ReactionException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must contain 8-128 letters, digits, '.', '_', ':', or '-'.");
        }
    }

    private String requestHash(String method, UUID postId, String type) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((method + ":" + postId + ":" + type).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    public record StoredCommand(String operation, ReactionResponse reaction) {
    }
}
