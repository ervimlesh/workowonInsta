package in.india.social.contentpost.business;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import in.india.social.contentpost.domain.PostStatus;
import in.india.social.contentpost.dto.PostMentionRequest;
import in.india.social.contentpost.dto.PostMediaRequest;
import in.india.social.contentpost.dto.PostResponse;
import in.india.social.contentpost.dto.PostWriteRequest;
import in.india.social.contentpost.repository.ContentPostRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ContentPostBusiness {
    private static final Pattern USER_ID_PATTERN = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final Pattern HASHTAG_PATTERN = Pattern.compile("(?<![\\p{L}\\p{N}_])#([\\p{L}\\p{N}_]{1,64})");
    private final ContentPostRepository repository;
    private final IdentityProfileClient identityProfileClient;
    private final SocialGraphAccessClient socialGraphAccessClient;
    private final MediaReadinessClient mediaReadinessClient;
    private final ModerationClient moderationClient;
    private final ObjectMapper objectMapper;

    public ContentPostBusiness(
            ContentPostRepository repository,
            IdentityProfileClient identityProfileClient,
            SocialGraphAccessClient socialGraphAccessClient,
            MediaReadinessClient mediaReadinessClient,
            ModerationClient moderationClient,
            ObjectMapper objectMapper) {
        this.repository = repository;
        this.identityProfileClient = identityProfileClient;
        this.socialGraphAccessClient = socialGraphAccessClient;
        this.mediaReadinessClient = mediaReadinessClient;
        this.moderationClient = moderationClient;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PostResponse createDraft(String authorId, PostWriteRequest request, String bearerToken) {
        validateUserId(authorId);
        validateRequest(request);
        List<String> hashtags = extractHashtags(request.caption());
        identityProfileClient.requireActiveUsers(mentionUserIds(request), bearerToken);
        PostResponse post = repository.createDraft(authorId, request, hashtags);
        recordEvent(post.id(), "PostCreated", post);
        return post;
    }

    @Transactional
    public PostResponse createAndPublish(String authorId, PostWriteRequest request, String bearerToken) {
        PostResponse draft = createDraft(authorId, request, bearerToken);
        return publish(authorId, draft.id(), bearerToken);
    }

    @Transactional
    public PostResponse update(
            String authorId,
            String postId,
            PostWriteRequest request,
            String bearerToken) {
        validateUserId(authorId);
        String normalizedPostId = validatePostId(postId);
        validateRequest(request);
        PostResponse owned = repository.findOwned(normalizedPostId, authorId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        identityProfileClient.requireActiveUsers(mentionUserIds(request), bearerToken);
        if (repository.updateOwned(normalizedPostId, authorId, request, extractHashtags(request.caption())) == 0) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND);
        }
        PostResponse updated = repository.findOwned(normalizedPostId, authorId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        recordEvent(updated.id(), "PostUpdated", updated);
        return updated;
    }

    @Transactional
    public PostResponse publish(String authorId, String postId, String bearerToken) {
        validateUserId(authorId);
        String normalizedPostId = validatePostId(postId);
        PostResponse draft = repository.findOwned(normalizedPostId, authorId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        if (draft.status() != PostStatus.DRAFT) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_PUBLISHABLE);
        }
        mediaReadinessClient.requireReady(repository.mediaIds(normalizedPostId), bearerToken);
        moderationClient.requireApproved(authorId, normalizedPostId, draft.caption(), draft.hashtags(), bearerToken);
        if (repository.publishOwned(normalizedPostId, authorId) == 0) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_PUBLISHABLE);
        }
        PostResponse published = repository.findOwned(normalizedPostId, authorId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        recordEvent(published.id(), "PostPublished", published);
        return published;
    }

    @Transactional
    public void delete(String authorId, String postId) {
        validateUserId(authorId);
        String normalizedPostId = validatePostId(postId);
        PostResponse owned = repository.findOwned(normalizedPostId, authorId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        if (repository.softDeleteOwned(normalizedPostId, authorId) == 0) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND);
        }
        recordEvent(owned.id(), "PostDeleted", new DeletedPost(owned.id(), authorId));
    }

    public List<PostResponse> postsByAuthor(String authorId, String viewerId, String bearerToken, int limit) {
        validateUserId(authorId);
        validateUserId(viewerId);
        int boundedLimit = Math.max(1, Math.min(limit, 100));
        boolean followsAuthor = authorId.equals(viewerId);
        if (!followsAuthor) {
            SocialGraphAccessClient.Relationship relationship =
                    socialGraphAccessClient.relationship(authorId, bearerToken);
            if (relationship.blockedByMe() || relationship.blockedYou()) {
                throw new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND);
            }
            followsAuthor = relationship.following();
        }
        return repository.findPublishedByAuthor(authorId, viewerId, followsAuthor, boundedLimit);
    }

    public List<PostResponse> ownDrafts(String authorId, int limit) {
        validateUserId(authorId);
        return repository.findOwnDrafts(authorId, Math.max(1, Math.min(limit, 100)));
    }

    public PostResponse postById(String postId, String viewerId, String bearerToken) {
        String normalizedPostId = validatePostId(postId);
        validateUserId(viewerId);
        PostResponse post = repository.findById(normalizedPostId)
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
        if (post.authorId().equals(viewerId)) return post;
        if (post.status() != PostStatus.PUBLISHED) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND);
        }
        SocialGraphAccessClient.Relationship relationship =
                socialGraphAccessClient.relationship(post.authorId(), bearerToken);
        if (relationship.blockedByMe() || relationship.blockedYou()) {
            throw new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND);
        }
        return repository.findVisibleById(normalizedPostId, viewerId, relationship.following())
                .orElseThrow(() -> new ContentPostException(ContentPostException.Reason.POST_NOT_FOUND));
    }

    private void validateRequest(PostWriteRequest request) {
        if (request == null || request.caption() == null || request.caption().isBlank()
                || request.caption().trim().length() > 5000) {
            throw new ContentPostException(ContentPostException.Reason.INVALID_CAPTION);
        }
        List<PostMediaRequest> media = request.media() == null ? List.of() : request.media();
        Set<Integer> orders = new HashSet<>();
        Set<String> mediaIds = new HashSet<>();
        for (PostMediaRequest item : media) {
            try {
                UUID.fromString(item.mediaId());
            } catch (IllegalArgumentException | NullPointerException exception) {
                throw new ContentPostException(ContentPostException.Reason.INVALID_METADATA);
            }
            if (item.sortOrder() < 0 || !orders.add(item.sortOrder()) || !mediaIds.add(item.mediaId())) {
                throw new ContentPostException(ContentPostException.Reason.INVALID_METADATA);
            }
        }

        List<PostMentionRequest> mentions = request.mentions() == null ? List.of() : request.mentions();
        int previousEnd = -1;
        for (PostMentionRequest mention : mentions.stream()
                .sorted(java.util.Comparator.comparingInt(PostMentionRequest::startOffset))
                .toList()) {
            if (!USER_ID_PATTERN.matcher(mention.userId()).matches()
                    || mention.startOffset() < 0
                    || mention.endOffset() <= mention.startOffset()
                    || mention.endOffset() > request.caption().length()
                    || mention.startOffset() < previousEnd) {
                throw new ContentPostException(ContentPostException.Reason.INVALID_MENTION);
            }
            previousEnd = mention.endOffset();
        }
    }

    private List<String> mentionUserIds(PostWriteRequest request) {
        return request.mentions() == null
                ? List.of()
                : request.mentions().stream().map(PostMentionRequest::userId).distinct().toList();
    }

    private List<String> extractHashtags(String caption) {
        Matcher matcher = HASHTAG_PATTERN.matcher(caption);
        List<String> hashtags = new ArrayList<>();
        while (matcher.find()) {
            String hashtag = matcher.group(1).toLowerCase(Locale.ROOT);
            if (!hashtags.contains(hashtag)) hashtags.add(hashtag);
        }
        return hashtags;
    }

    private void recordEvent(String postId, String eventType, Object payload) {
        try {
            repository.recordOutbox(postId, eventType, objectMapper.writeValueAsString(payload));
        } catch (JacksonException exception) {
            throw new IllegalStateException("Post event could not be serialized.", exception);
        }
    }

    private String validatePostId(String postId) {
        try {
            return UUID.fromString(postId).toString();
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ContentPostException(ContentPostException.Reason.INVALID_POST_ID);
        }
    }

    private void validateUserId(String userId) {
        if (userId == null || !USER_ID_PATTERN.matcher(userId).matches()) {
            throw new ContentPostException(ContentPostException.Reason.INVALID_USER_ID);
        }
    }

    private record DeletedPost(String postId, String authorId) {
    }
}
