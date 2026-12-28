package in.india.social.sharesave.controller;

import in.india.social.sharesave.application.ShareSaveService;
import in.india.social.sharesave.application.ShareSaveService.CollectionResponse;
import in.india.social.sharesave.application.ShareSaveService.InternalShareResponse;
import in.india.social.sharesave.application.ShareSaveService.SavedItemResponse;
import in.india.social.sharesave.application.ShareSaveService.ShareLinkResponse;
import in.india.social.sharesave.application.ShareSaveService.SharedPostResponse;
import in.india.social.sharesave.security.ShareSaveUserIds;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1")
public class ShareSaveController {
    private final ShareSaveService service;

    public ShareSaveController(ShareSaveService service) {
        this.service = service;
    }

    @GetMapping("/share-save/capabilities")
    public Map<String, String> capabilities() {
        return Map.of("service", "share-save", "status", "READY",
                "responsibility", "Private collections, saved posts and expiring share links.");
    }

    @PutMapping("/posts/{postId}/save")
    public SavedItemResponse savePost(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID postId,
            @Valid @RequestBody(required = false) SaveRequest request) {
        UUID collectionId = request == null ? null : request.collectionId();
        return service.save(userId(jwt), postId, collectionId, bearerToken(authorization));
    }

    @DeleteMapping("/posts/{postId}/save")
    public ResponseEntity<Void> unsavePost(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID postId) {
        service.unsave(userId(jwt), postId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/posts/{postId}/collection")
    public SavedItemResponse moveSavedPost(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID postId,
            @RequestBody MoveSavedPostRequest request) {
        return service.moveSavedItem(userId(jwt), postId, request.collectionId(), bearerToken(authorization));
    }

    @GetMapping("/users/me/saved")
    public List<SavedItemResponse> savedPosts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestParam(required = false) UUID collectionId,
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(defaultValue = "0") int offset) {
        return service.savedItems(userId(jwt), collectionId, limit, offset, bearerToken(authorization));
    }

    @PostMapping("/collections")
    public ResponseEntity<CollectionResponse> createCollection(
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CollectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCollection(userId(jwt), request.name()));
    }

    @GetMapping("/collections")
    public List<CollectionResponse> collections(@AuthenticationPrincipal Jwt jwt) {
        return service.collections(userId(jwt));
    }

    @PatchMapping("/collections/{collectionId}")
    public CollectionResponse renameCollection(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID collectionId,
            @Valid @RequestBody CollectionRequest request) {
        return service.renameCollection(userId(jwt), collectionId, request.name());
    }

    @DeleteMapping("/collections/{collectionId}")
    public ResponseEntity<Void> deleteCollection(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID collectionId) {
        service.deleteCollection(userId(jwt), collectionId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/collections/{collectionId}/items/{postId}")
    public ResponseEntity<Void> addCollectionItem(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable UUID collectionId,
            @PathVariable UUID postId) {
        service.addCollectionItem(
                userId(jwt), collectionId, postId, bearerToken(authorization));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/collections/{collectionId}/items/{postId}")
    public ResponseEntity<Void> removeCollectionItem(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID collectionId,
            @PathVariable UUID postId) {
        service.removeCollectionItem(userId(jwt), collectionId, postId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/shares")
    public ResponseEntity<InternalShareResponse> shareInternally(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody InternalShareRequest request) {
        UUID recipient = request.recipientId() == null || request.recipientId().isBlank()
                ? null : UUID.fromString(request.recipientId());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.shareInternally(
                userId(jwt), request.postId(), request.channel(), recipient, bearerToken(authorization)));
    }

    @PostMapping("/share-save/links")
    public ResponseEntity<ShareLinkResponse> createShareLink(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @Valid @RequestBody CreateShareLinkRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createShareLink(
                userId(jwt), request.postId(), request.expiresInSeconds(), bearerToken(authorization)));
    }

    @GetMapping("/share-save/links/token/{token}")
    public SharedPostResponse resolveShareLink(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @PathVariable @Size(min = 20, max = 100) String token) {
        return service.resolveShareLink(token, bearerToken(authorization));
    }

    @DeleteMapping("/share-save/links/{linkId}")
    public ResponseEntity<Void> revokeShareLink(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID linkId) {
        service.revokeShareLink(userId(jwt), linkId);
        return ResponseEntity.noContent().build();
    }

    private UUID userId(Jwt jwt) {
        return ShareSaveUserIds.fromIdentityId(jwt.getClaimAsString("userId"));
    }

    private String bearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new IllegalArgumentException("A bearer token is required.");
        }
        return authorization.substring(7);
    }

    public record SaveRequest(UUID collectionId) {
    }

    public record MoveSavedPostRequest(UUID collectionId) {
    }

    public record CollectionRequest(
            @NotBlank @Size(max = 120) String name) {
    }

    public record InternalShareRequest(
            @jakarta.validation.constraints.NotNull UUID postId,
            @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{1,32}") String channel,
            @Size(max = 36) String recipientId) {
    }

    public record CreateShareLinkRequest(
            @jakarta.validation.constraints.NotNull UUID postId,
            Long expiresInSeconds) {
    }
}
