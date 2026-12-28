package in.india.social.comment.application;

import in.india.social.comment.controller.response.CommentResponse;
import in.india.social.comment.domain.CommentException;
import in.india.social.comment.domain.CommentRules.ValidatedComment;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository;
import in.india.social.comment.security.CommentUserIds;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CommentCommandService {
    private final CommentRepository repository;

    public CommentCommandService(CommentRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public CommentResponse create(
            UUID postId,
            UUID commentId,
            String externalAuthorId,
            String parentCommentId,
            ValidatedComment validated,
            String status,
            int maximumDepth) {
        UUID parentId = parentCommentId == null ? null : parseUuid(parentCommentId, "parentCommentId");
        return repository.create(
                postId,
                commentId,
                CommentUserIds.fromIdentityId(externalAuthorId),
                externalAuthorId,
                parentId,
                validated.body(),
                status,
                validated.mentions(),
                validated.mentions().stream().map(mention -> mention.userId()).toList(),
                maximumDepth);
    }

    @Transactional
    public CommentResponse edit(
            UUID commentId,
            String externalAuthorId,
            ValidatedComment validated,
            String status) {
        return repository.edit(
                commentId,
                CommentUserIds.fromIdentityId(externalAuthorId),
                validated.body(),
                status,
                validated.mentions(),
                validated.mentions().stream().map(mention -> mention.userId()).toList());
    }

    @Transactional
    public void delete(UUID commentId, String externalAuthorId) {
        repository.deleteOwned(commentId, CommentUserIds.fromIdentityId(externalAuthorId));
    }

    @Transactional
    public boolean report(
            UUID commentId,
            String reporterIdentityId,
            String reason,
            String details) {
        CommentRepository.CommentRecord comment = repository.findById(commentId)
                .filter(record -> "VISIBLE".equals(record.status()))
                .orElseThrow(() -> new CommentException(HttpStatus.NOT_FOUND, "Comment is not available for reporting."));
        return repository.report(
                comment.id(),
                CommentUserIds.fromIdentityId(reporterIdentityId),
                reporterIdentityId,
                reason,
                details);
    }

    @Transactional
    public void moderate(UUID commentId, String status, String reason) {
        repository.moderate(commentId, status, reason);
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new CommentException(HttpStatus.BAD_REQUEST, field + " must be a UUID.", exception);
        }
    }
}
