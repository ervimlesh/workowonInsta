package in.india.social.comment.application;

import in.india.social.comment.controller.response.CommentPageResponse;
import in.india.social.comment.controller.response.CommentResponse;
import in.india.social.comment.domain.CommentCursorCodec;
import in.india.social.comment.domain.CommentException;
import in.india.social.comment.domain.CommentRules;
import in.india.social.comment.domain.CommentRules.ValidatedComment;
import in.india.social.comment.infrastructure.client.ContentPostClient;
import in.india.social.comment.infrastructure.client.ContentPostClient.PostPolicy;
import in.india.social.comment.infrastructure.client.SocialGraphClient;
import in.india.social.comment.infrastructure.client.SocialGraphClient.Relationship;
import in.india.social.comment.infrastructure.client.TrustSafetyClient;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository.CommentCursor;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository.CommentPage;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository.CommentRecord;
import in.india.social.comment.security.CommentUserIds;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class CommentService {
    private final CommentRepository repository;
    private final CommentCommandService commandService;
    private final CommentRules rules;
    private final CommentCursorCodec cursorCodec;
    private final ContentPostClient contentClient;
    private final SocialGraphClient socialGraphClient;
    private final TrustSafetyClient trustSafetyClient;
    private final int maxPageSize;

    public CommentService(
            CommentRepository repository,
            CommentCommandService commandService,
            CommentRules rules,
            CommentCursorCodec cursorCodec,
            ContentPostClient contentClient,
            SocialGraphClient socialGraphClient,
            TrustSafetyClient trustSafetyClient,
            @Value("${app.comment.page-size:100}") int maxPageSize) {
        this.repository = repository;
        this.commandService = commandService;
        this.rules = rules;
        this.cursorCodec = cursorCodec;
        this.contentClient = contentClient;
        this.socialGraphClient = socialGraphClient;
        this.trustSafetyClient = trustSafetyClient;
        this.maxPageSize = Math.max(1, Math.min(maxPageSize, 100));
    }

    public CommentResponse create(
            String identityId,
            String postId,
            String parentCommentId,
            String body,
            String bearerToken) {
        userId(identityId);
        UUID postUuid = postUuid(postId);
        ValidatedComment validated = rules.validate(body);
        PostPolicy post = visiblePost(postUuid, bearerToken);
        requireCommentPermission(identityId, post, bearerToken);
        TrustSafetyClient.ModerationDecision decision =
                trustSafetyClient.evaluate(identityId, postUuid.toString(), validated.body(), bearerToken);
        String status = decision.approved() ? "VISIBLE" : "PENDING";
        return commandService.create(
                postUuid,
                UUID.randomUUID(),
                identityId,
                parentCommentId,
                validated,
                status,
                rules.maximumDepth());
    }

    public CommentPageResponse list(
            String identityId,
            String postId,
            String cursorToken,
            int requestedLimit,
            String bearerToken) {
        UUID userId = userId(identityId);
        UUID postUuid = postUuid(postId);
        if (requestedLimit < 1 || requestedLimit > maxPageSize) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "limit must be between 1 and " + maxPageSize + ".");
        }
        PostPolicy post = visiblePost(postUuid, bearerToken);
        requireCommentPermission(identityId, post, bearerToken);
        CommentCursor cursor = null;
        if (cursorToken != null) {
            cursorCodec.validate(cursorToken);
            cursor = repository.findCursor(postUuid, userId, hash(cursorToken))
                    .orElseThrow(() -> new CommentException(HttpStatus.BAD_REQUEST, "Comment cursor is invalid or expired."));
        }
        CommentPage page = repository.findPage(
                postUuid,
                cursor == null ? null : cursor.createdAt(),
                cursor == null ? null : cursor.commentId(),
                requestedLimit + 1);
        boolean hasMore = page.rows().size() > requestedLimit;
        List<CommentRecord> visible = page.rows().stream().limit(requestedLimit).toList();
        String nextCursor = null;
        if (hasMore && !visible.isEmpty()) {
            CommentRecord last = visible.getLast();
            nextCursor = cursorCodec.newToken();
            repository.saveCursor(postUuid, userId, hash(nextCursor), last.createdAt(), last.id());
        }
        List<CommentResponse> items = visible.stream()
                .map(comment -> repository.toResponse(comment, page.mentions().getOrDefault(comment.id(), List.of())))
                .toList();
        return new CommentPageResponse(items, nextCursor, hasMore);
    }

    public CommentResponse edit(String identityId, String commentId, String body, String bearerToken) {
        UUID userId = userId(identityId);
        UUID commentUuid = commentUuid(commentId);
        CommentRecord existing = repository.findOwned(commentUuid, userId)
                .orElseThrow(() -> new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for editing."));
        ValidatedComment validated = rules.validate(body);
        PostPolicy post = visiblePost(existing.postId(), bearerToken);
        requireCommentPermission(identityId, post, bearerToken);
        TrustSafetyClient.ModerationDecision decision =
                trustSafetyClient.evaluate(identityId, existing.postId().toString(), validated.body(), bearerToken);
        return commandService.edit(commentUuid, identityId, validated, decision.approved() ? "VISIBLE" : "PENDING");
    }

    public void delete(String identityId, String commentId) {
        commandService.delete(commentUuid(commentId), identityId);
    }

    public boolean report(
            String identityId,
            String commentId,
            String reason,
            String details,
            String bearerToken) {
        UUID commentUuid = commentUuid(commentId);
        CommentRecord existing = repository.findById(commentUuid)
                .filter(comment -> "VISIBLE".equals(comment.status()))
                .orElseThrow(() -> new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for reporting."));
        visiblePost(existing.postId(), bearerToken);
        String normalizedReason = reason.trim().toUpperCase(java.util.Locale.ROOT);
        if (!normalizedReason.matches("[A-Z_]{2,40}")) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Report reason must be a 2-40 character code.");
        }
        return commandService.report(commentUuid, identityId, normalizedReason, details);
    }

    public void moderate(String commentId, String status, String reason) {
        commandService.moderate(commentUuid(commentId), status, reason);
    }

    private PostPolicy visiblePost(UUID postId, String bearerToken) {
        return contentClient.requireVisiblePost(postId.toString(), bearerToken);
    }

    private void requireCommentPermission(String identityId, PostPolicy post, String bearerToken) {
        if (post.commentsPolicy() == null) {
            throw new CommentException(HttpStatus.BAD_GATEWAY, "Post does not provide a comments policy.");
        }
        switch (post.commentsPolicy().toUpperCase(java.util.Locale.ROOT)) {
            case "EVERYONE" -> {
            }
            case "NONE" -> throw new CommentException(HttpStatus.FORBIDDEN, "Comments are disabled for this post.");
            case "FOLLOWERS" -> {
                if (post.authorId().equals(identityId)) {
                    return;
                }
                Relationship relationship = socialGraphClient.relationship(post.authorId(), bearerToken);
                if (relationship.blockedByMe() || relationship.blockedYou()) {
                    throw new CommentException(HttpStatus.NOT_FOUND, "Post is not available.");
                }
                if (!relationship.following()) {
                    throw new CommentException(HttpStatus.FORBIDDEN, "Only followers may comment on this post.");
                }
            }
            default -> throw new CommentException(HttpStatus.BAD_GATEWAY, "Post comments policy is invalid.");
        }
    }

    private UUID userId(String identityId) {
        try {
            return CommentUserIds.fromIdentityId(identityId);
        } catch (IllegalArgumentException exception) {
            throw new CommentException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is missing.", exception);
        }
    }

    private UUID postUuid(String postId) {
        return commentUuid(postId);
    }

    private UUID commentUuid(String id) {
        try {
            return UUID.fromString(id);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new CommentException(HttpStatus.BAD_REQUEST, "Resource ID must be a UUID.", exception);
        }
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
