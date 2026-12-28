package in.india.social.mediaupload.business;

import in.india.social.mediaupload.domain.UploadPolicy;
import in.india.social.mediaupload.dto.CompleteUploadRequest;
import in.india.social.mediaupload.dto.CreateUploadRequest;
import in.india.social.mediaupload.dto.MediaStatusResponse;
import in.india.social.mediaupload.dto.UploadPartResponse;
import in.india.social.mediaupload.dto.UploadSessionResponse;
import in.india.social.mediaupload.infrastructure.S3MediaStorage;
import in.india.social.mediaupload.repository.MediaUploadRepository;
import in.india.social.mediaupload.repository.MediaUploadRepository.MediaStatus;
import in.india.social.mediaupload.repository.MediaUploadRepository.UploadSession;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class S3MediaUploadService {
    private final MediaUploadRepository repository;
    private final S3MediaStorage storage;
    private final UploadPolicy policy;
    private final long sessionTtlMinutes;

    public S3MediaUploadService(
            MediaUploadRepository repository,
            S3MediaStorage storage,
            UploadPolicy policy,
            @Value("${app.media.upload-session-ttl-minutes:10}") long sessionTtlMinutes) {
        if (sessionTtlMinutes < 5 || sessionTtlMinutes > 15) {
            throw new IllegalArgumentException("Upload session TTL must be between 5 and 15 minutes.");
        }
        this.repository = repository;
        this.storage = storage;
        this.policy = policy;
        this.sessionTtlMinutes = sessionTtlMinutes;
    }

    public UploadSessionResponse initiate(UUID ownerId, CreateUploadRequest request) {
        storage.bucket();
        UploadPolicy.Selection selection = policy.validate(
                request.mimeType(), request.expectedSize(), request.checksumSha256(), request.uploadMode());
        UUID uploadId = UUID.randomUUID();
        UUID mediaId = UUID.randomUUID();
        String key = ownerId + "/" + mediaId;
        String multipartId = null;
        String uploadUrl = null;
        if ("MULTIPART".equals(selection.uploadMode())) {
            multipartId = storage.createMultipart(
                    key, selection.mimeType(), selection.checksumSha256(), request.expectedSize());
        } else {
            uploadUrl = storage.presignPut(
                    key, selection.mimeType(), selection.checksumSha256(), request.expectedSize());
        }
        Instant expiresAt = Instant.now().plusSeconds(sessionTtlMinutes * 60);
        UploadSession session = new UploadSession(
                uploadId,
                mediaId,
                ownerId,
                storage.bucket(),
                key,
                multipartId,
                selection.mimeType(),
                request.expectedSize(),
                selection.checksumSha256(),
                selection.uploadMode(),
                "INITIATED",
                expiresAt);
        try {
            repository.createSession(session);
        } catch (RuntimeException exception) {
            if (multipartId != null) {
                try {
                    storage.abortMultipart(key, multipartId);
                } catch (RuntimeException cleanupException) {
                    exception.addSuppressed(cleanupException);
                }
            }
            throw exception;
        }
        return new UploadSessionResponse(
                uploadId.toString(),
                mediaId.toString(),
                session.uploadMode(),
                session.status(),
                "PUT",
                uploadUrl,
                "MULTIPART".equals(session.uploadMode())
                        ? "/api/v1/media/uploads/" + uploadId + "/parts/{partNumber}"
                        : null,
                "MULTIPART".equals(session.uploadMode()) ? S3MediaStorage.MULTIPART_PART_SIZE_BYTES : 0,
                session.expectedSize(),
                session.mimeType(),
                session.checksumSha256(),
                "SIMPLE".equals(session.uploadMode())
                        ? storage.checksumHeaderValue(session.checksumSha256())
                        : null,
                expiresAt);
    }

    public UploadPartResponse presignPart(UUID ownerId, UUID uploadId, int partNumber) {
        UploadSession session = ownedSession(ownerId, uploadId);
        ensureActive(session);
        if (!"MULTIPART".equals(session.uploadMode())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This upload session is not multipart.");
        }
        long parts = (session.expectedSize() + S3MediaStorage.MULTIPART_PART_SIZE_BYTES - 1)
                / S3MediaStorage.MULTIPART_PART_SIZE_BYTES;
        if (partNumber < 1 || partNumber > parts) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Part number is outside the expected upload range.");
        }
        long partOffset = (long) (partNumber - 1) * S3MediaStorage.MULTIPART_PART_SIZE_BYTES;
        long contentLength = Math.min(
                S3MediaStorage.MULTIPART_PART_SIZE_BYTES, session.expectedSize() - partOffset);
        return new UploadPartResponse(
                partNumber,
                "PUT",
                contentLength,
                storage.presignPart(session.objectKey(), session.multipartId(), partNumber, contentLength),
                Instant.now().plus(S3MediaStorage.URL_TTL));
    }

    public MediaStatusResponse complete(
            UUID ownerId, UUID uploadId, CompleteUploadRequest request) {
        UploadSession session = ownedSession(ownerId, uploadId);
        if ("COMPLETED".equals(session.status())) {
            return status(ownerId, session.mediaId());
        }
        ensureActive(session);

        if ("MULTIPART".equals(session.uploadMode())) {
            validateParts(session, request);
            storage.completeMultipart(session.objectKey(), session.multipartId(), request.parts());
        } else if (request != null && request.parts() != null && !request.parts().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Simple uploads do not accept multipart parts.");
        }

        final S3MediaStorage.VerifiedObject verified;
        try {
            verified = storage.verify(
                    session.objectKey(), session.mimeType(), session.expectedSize(), session.checksumSha256());
        } catch (MediaUploadException exception) {
            if (exception.isIntegrityFailure()) {
                repository.rejectSession(session.uploadId(), session.mediaId(), exception.getReason());
                storage.deleteObject(session.objectKey());
            }
            throw exception;
        }
        if (verified.sizeBytes() != session.expectedSize()
                || !verified.checksumSha256().equalsIgnoreCase(session.checksumSha256())) {
            repository.rejectSession(session.uploadId(), session.mediaId(), "Object verification failed.");
            storage.deleteObject(session.objectKey());
            throw MediaUploadException.integrityFailure("Uploaded object verification failed.");
        }
        try {
            repository.completeSession(session);
        } catch (IllegalStateException exception) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Upload session was completed by another request.", exception);
        }
        return status(ownerId, session.mediaId());
    }

    public MediaStatusResponse status(UUID ownerId, UUID mediaId) {
        MediaStatus media = repository.findOwnedMedia(mediaId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Media not found."));
        return new MediaStatusResponse(
                media.mediaId().toString(),
                media.status(),
                media.scanStatus(),
                media.lifecycleStatus(),
                media.mimeType(),
                media.sizeBytes(),
                media.checksumSha256(),
                media.createdAt());
    }

    public void abort(UUID ownerId, UUID uploadId) {
        UploadSession session = ownedSession(ownerId, uploadId);
        if (!"INITIATED".equals(session.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only active upload sessions can be aborted.");
        }
        if (session.multipartId() != null) {
            storage.abortMultipart(session.objectKey(), session.multipartId());
        }
        storage.deleteObject(session.objectKey());
        repository.abortSession(session.uploadId());
    }

    public void applyScanResult(UUID mediaId, String result, String reason) {
        if ("CLEAN".equalsIgnoreCase(result)) {
            repository.updateScanStatus(mediaId, "CLEAN", true, null);
        } else if ("REJECTED".equalsIgnoreCase(result)) {
            repository.updateScanStatus(mediaId, "REJECTED", false,
                    reason == null || reason.isBlank() ? "Media rejected by scan." : reason);
        } else {
            throw new IllegalArgumentException("Scan result must be CLEAN or REJECTED.");
        }
    }

    public void cleanExpiredSessions() {
        for (UploadSession session : repository.findExpiredSessions(100)) {
            if (session.multipartId() != null) {
                storage.abortMultipart(session.objectKey(), session.multipartId());
            }
            storage.deleteObject(session.objectKey());
            repository.expireSession(session);
        }
    }

    private UploadSession ownedSession(UUID ownerId, UUID uploadId) {
        return repository.findOwnedSession(uploadId, ownerId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Upload session not found."));
    }

    private void ensureActive(UploadSession session) {
        if (!"INITIATED".equals(session.status())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Upload session is not active.");
        }
        if (!session.expiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Upload session has expired.");
        }
    }

    private void validateParts(UploadSession session, CompleteUploadRequest request) {
        if (request == null || request.parts() == null || request.parts().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Multipart completion requires the uploaded part ETags.");
        }
        long expectedParts = (session.expectedSize() + S3MediaStorage.MULTIPART_PART_SIZE_BYTES - 1)
                / S3MediaStorage.MULTIPART_PART_SIZE_BYTES;
        List<Integer> numbers = request.parts().stream()
                .map(CompleteUploadRequest.Part::partNumber)
                .sorted()
                .toList();
        if (numbers.size() != expectedParts) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Multipart completion must include every expected part.");
        }
        for (int index = 0; index < numbers.size(); index++) {
            if (numbers.get(index) != index + 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Multipart part numbers must be contiguous and unique.");
            }
        }
    }
}
