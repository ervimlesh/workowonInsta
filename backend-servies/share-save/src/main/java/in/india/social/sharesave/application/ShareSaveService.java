package in.india.social.sharesave.application;

import in.india.social.sharesave.domain.ShareSaveException;
import in.india.social.sharesave.domain.ShareTokenCodec;
import in.india.social.sharesave.application.port.PostVisibilityPort;
import in.india.social.sharesave.application.port.PostVisibilityPort.VisiblePost;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository.CollectionRecord;
import in.india.social.sharesave.infrastructure.persistence.ShareSaveRepository.ShareLinkRecord;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Service
public class ShareSaveService {
    private final ShareSaveRepository repository;
    private final PostVisibilityPort content;
    private final ShareTokenCodec tokenCodec;
    private final ObjectMapper mapper;
    private final Duration defaultTokenTtl;
    private final Duration maxTokenTtl;
    private final String publicBaseUrl;

    public ShareSaveService(
            ShareSaveRepository repository,
            PostVisibilityPort content,
            ShareTokenCodec tokenCodec,
            ObjectMapper mapper,
            @Value("${app.share.default-token-ttl:7d}") Duration defaultTokenTtl,
            @Value("${app.share.max-token-ttl:30d}") Duration maxTokenTtl,
            @Value("${app.share.public-base-url:http://localhost:8090}") String publicBaseUrl) {
        this.repository = repository;
        this.content = content;
        this.tokenCodec = tokenCodec;
        this.mapper = mapper;
        this.defaultTokenTtl = defaultTokenTtl;
        this.maxTokenTtl = maxTokenTtl;
        this.publicBaseUrl = publicBaseUrl.replaceAll("/+$", "");
        if (defaultTokenTtl.compareTo(Duration.ofMinutes(5)) < 0
                || maxTokenTtl.compareTo(Duration.ofMinutes(5)) < 0
                || defaultTokenTtl.compareTo(maxTokenTtl) > 0) {
            throw new IllegalStateException("Share-link TTL settings must allow a 5-minute minimum and default TTL.");
        }
    }

    @Transactional
    public SavedItemResponse save(UUID userId, UUID postId, UUID collectionId, String bearerToken) {
        requireVisible(postId, bearerToken);
        requireOwnedCollection(userId, collectionId);
        ShareSaveRepository.SaveResult result = repository.save(userId, postId, collectionId);
        if (result.savedPostCreated()) {
            addEvent(postId, "PostSaved", Map.of(
                    "userId", userId.toString(), "postId", postId.toString(),
                    "collectionId", collectionId == null ? "" : collectionId.toString()));
        }
        if (result.collectionItemCreated()) {
            addEvent(postId, "CollectionItemAdded", Map.of(
                    "userId", userId.toString(), "postId", postId.toString(),
                    "collectionId", collectionId.toString()));
        }
        return repository.findSavedItem(userId, postId)
                .map(item -> new SavedItemResponse(item.postId(), item.collectionId(), item.savedAt()))
                .orElseThrow();
    }

    @Transactional
    public boolean unsave(UUID userId, UUID postId) {
        boolean removed = repository.unsave(userId, postId);
        if (removed) {
            addEvent(postId, "PostUnsaved", Map.of("userId", userId.toString(), "postId", postId.toString()));
        }
        return removed;
    }

    @Transactional
    public SavedItemResponse moveSavedItem(UUID userId, UUID postId, UUID collectionId, String bearerToken) {
        requireVisible(postId, bearerToken);
        requireOwnedCollection(userId, collectionId);
        Optional<ShareSaveRepository.SavedItemRecord> previous = repository.findSavedItem(userId, postId);
        if (!repository.moveSavedItem(userId, postId, collectionId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Saved post was not found.");
        }
        Optional<ShareSaveRepository.SavedItemRecord> updated = repository.findSavedItem(userId, postId);
        if (previous.isPresent() && !Objects.equals(previous.get().collectionId(), collectionId)) {
            addEvent(postId, "CollectionItemMoved", Map.of(
                    "userId", userId.toString(), "postId", postId.toString(),
                    "collectionId", collectionId == null ? "" : collectionId.toString()));
        }
        return updated.map(item -> new SavedItemResponse(item.postId(), item.collectionId(), item.savedAt()))
                .orElseThrow();
    }

    @Transactional(readOnly = true)
    public List<SavedItemResponse> savedItems(
            UUID userId, UUID collectionId, int requestedLimit, int requestedOffset, String bearerToken) {
        requireOwnedCollection(userId, collectionId);
        int limit = Math.max(1, Math.min(requestedLimit, 100));
        int offset = Math.max(0, requestedOffset);
        return repository.savedItems(userId, collectionId, limit, offset).stream()
                .filter(item -> visible(item.postId(), bearerToken))
                .map(item -> new SavedItemResponse(item.postId(), item.collectionId(), item.savedAt()))
                .toList();
    }

    @Transactional
    public boolean addCollectionItem(
            UUID userId, UUID collectionId, UUID postId, String bearerToken) {
        requireVisible(postId, bearerToken);
        requireOwnedCollection(userId, collectionId);
        if (!repository.isSaved(userId, postId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Saved post was not found.");
        }
        boolean added = repository.addCollectionItem(userId, collectionId, postId);
        if (added) {
            addEvent(postId, "CollectionItemAdded", Map.of(
                    "userId", userId.toString(), "postId", postId.toString(),
                    "collectionId", collectionId.toString()));
        }
        return added;
    }

    @Transactional
    public boolean removeCollectionItem(UUID userId, UUID collectionId, UUID postId) {
        requireOwnedCollection(userId, collectionId);
        if (!repository.removeCollectionItem(userId, collectionId, postId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Collection item was not found.");
        }
        addEvent(postId, "CollectionItemRemoved", Map.of(
                "userId", userId.toString(), "postId", postId.toString(),
                "collectionId", collectionId.toString()));
        return true;
    }

    @Transactional
    public CollectionResponse createCollection(UUID userId, String name) {
        CollectionRecord collection = repository.createCollection(userId, UUID.randomUUID(), name.trim());
        addEvent(collection.id(), "CollectionCreated", Map.of(
                "userId", userId.toString(), "collectionId", collection.id().toString(),
                "visibility", "PRIVATE"));
        return collectionResponse(collection);
    }

    @Transactional(readOnly = true)
    public List<CollectionResponse> collections(UUID userId) {
        return repository.collections(userId).stream().map(this::collectionResponse).toList();
    }

    @Transactional
    public CollectionResponse renameCollection(UUID userId, UUID collectionId, String name) {
        if (!repository.renameCollection(userId, collectionId, name.trim())) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Collection was not found.");
        }
        addEvent(collectionId, "CollectionRenamed", Map.of(
                "userId", userId.toString(), "collectionId", collectionId.toString()));
        return repository.collections(userId).stream().filter(c -> c.id().equals(collectionId))
                .findFirst().map(this::collectionResponse).orElseThrow();
    }

    @Transactional
    public void deleteCollection(UUID userId, UUID collectionId) {
        if (!repository.deleteCollection(userId, collectionId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Collection was not found.");
        }
        addEvent(collectionId, "CollectionDeleted", Map.of(
                "userId", userId.toString(), "collectionId", collectionId.toString()));
    }

    @Transactional
    public InternalShareResponse shareInternally(
            UUID actorId, UUID postId, String channel, UUID recipientId, String bearerToken) {
        VisiblePost post = requireVisible(postId, bearerToken);
        UUID id = UUID.randomUUID();
        repository.createInternalShare(actorId, postId, id, channel.trim().toUpperCase(), recipientId);
        addEvent(postId, "PostShared", Map.of(
                "shareId", id.toString(), "actorId", actorId.toString(),
                "postId", postId.toString(), "recipientId", recipientId == null ? "" : recipientId.toString(),
                "channel", channel.trim().toUpperCase()));
        return new InternalShareResponse(id, postId, post.authorId(), channel.trim().toUpperCase(), Instant.now());
    }

    @Transactional
    public ShareLinkResponse createShareLink(
            UUID actorId, UUID postId, Long requestedTtlSeconds, String bearerToken) {
        requireVisible(postId, bearerToken);
        Duration ttl = requestedTtlSeconds == null ? defaultTokenTtl : Duration.ofSeconds(requestedTtlSeconds);
        if (ttl.compareTo(Duration.ofMinutes(5)) < 0 || ttl.compareTo(maxTokenTtl) > 0) {
            throw new ShareSaveException(HttpStatus.BAD_REQUEST,
                    "Share-link lifetime must be at least 5 minutes and no longer than the configured maximum.");
        }
        String token = tokenCodec.generate();
        UUID id = UUID.randomUUID();
        Instant expiresAt = Instant.now().plus(ttl);
        repository.createShareLink(id, actorId, postId, tokenCodec.hash(token), expiresAt);
        addEvent(postId, "ShareLinkCreated", Map.of(
                "shareLinkId", id.toString(), "actorId", actorId.toString(),
                "postId", postId.toString(), "expiresAt", expiresAt.toString()));
        return new ShareLinkResponse(
                id, publicBaseUrl + "/api/v1/share-save/links/token/" + token, expiresAt);
    }

    @Transactional(readOnly = true)
    public SharedPostResponse resolveShareLink(String token, String bearerToken) {
        ShareLinkRecord link = repository.activeShareLink(tokenCodec.hash(token))
                .orElseThrow(() -> new ShareSaveException(HttpStatus.NOT_FOUND, "Share link is invalid or expired."));
        VisiblePost post = requireVisible(link.postId(), bearerToken);
        return new SharedPostResponse(link.postId(), post.authorId(), link.expiresAt());
    }

    @Transactional
    public void revokeShareLink(UUID actorId, UUID linkId) {
        if (!repository.revokeShareLink(actorId, linkId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Share link was not found.");
        }
        addEvent(linkId, "ShareLinkRevoked", Map.of(
                "shareLinkId", linkId.toString(), "actorId", actorId.toString()));
    }

    private void requireOwnedCollection(UUID userId, UUID collectionId) {
        if (collectionId != null && !repository.ownsCollection(userId, collectionId)) {
            throw new ShareSaveException(HttpStatus.NOT_FOUND, "Private collection was not found.");
        }
    }

    private VisiblePost requireVisible(UUID postId, String bearerToken) {
        return content.requireVisiblePublishedPost(postId, bearerToken);
    }

    private boolean visible(UUID postId, String bearerToken) {
        try {
            requireVisible(postId, bearerToken);
            return true;
        } catch (ShareSaveException exception) {
            if (exception.status() == HttpStatus.NOT_FOUND) {
                return false;
            }
            throw exception;
        }
    }

    private CollectionResponse collectionResponse(CollectionRecord collection) {
        return new CollectionResponse(collection.id(), collection.name(), "PRIVATE", collection.createdAt());
    }

    private void addEvent(UUID aggregateId, String eventType, Map<String, String> payload) {
        try {
            repository.addOutboxEvent(UUID.randomUUID(), aggregateId, eventType, mapper.writeValueAsString(payload));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Could not encode engagement event.", exception);
        }
    }

    public record SavedItemResponse(UUID postId, UUID collectionId, Instant savedAt) {
    }

    public record CollectionResponse(UUID id, String name, String visibility, Instant createdAt) {
    }

    public record InternalShareResponse(UUID id, UUID postId, String authorId, String channel, Instant createdAt) {
    }

    public record ShareLinkResponse(UUID id, String url, Instant expiresAt) {
    }

    public record SharedPostResponse(UUID postId, String authorId, Instant linkExpiresAt) {
    }
}
