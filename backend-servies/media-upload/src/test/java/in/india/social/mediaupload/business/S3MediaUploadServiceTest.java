package in.india.social.mediaupload.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.mediaupload.domain.UploadPolicy;
import in.india.social.mediaupload.dto.CreateUploadRequest;
import in.india.social.mediaupload.infrastructure.S3MediaStorage;
import in.india.social.mediaupload.repository.MediaUploadRepository;
import in.india.social.mediaupload.repository.MediaUploadRepository.UploadSession;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class S3MediaUploadServiceTest {
    private static final String CHECKSUM = "a".repeat(64);

    @Mock
    private MediaUploadRepository repository;
    @Mock
    private S3MediaStorage storage;

    private S3MediaUploadService service;

    @BeforeEach
    void setUp() {
        service = new S3MediaUploadService(
                repository,
                storage,
                new UploadPolicy(5L * 1024 * 1024 * 1024, 100L * 1024 * 1024),
                10);
    }

    @Test
    void createsSimpleSessionWithConstrainedUploadMetadata() {
        UUID ownerId = UUID.randomUUID();
        when(storage.bucket()).thenReturn("private-media");
        when(storage.presignPut(anyString(), anyString(), anyString(), anyLong())).thenReturn("https://s3/upload");
        when(storage.checksumHeaderValue(CHECKSUM)).thenReturn("base64-sha");

        var response = service.initiate(
                ownerId, new CreateUploadRequest("image/png", 512, CHECKSUM, "SIMPLE"));

        assertEquals("SIMPLE", response.uploadMode());
        assertEquals("PUT", response.uploadMethod());
        assertEquals(512, response.expectedSize());
        assertEquals("base64-sha", response.requiredChecksumHeader());
        assertEquals("https://s3/upload", response.uploadUrl());
        ArgumentCaptor<UploadSession> session = ArgumentCaptor.forClass(UploadSession.class);
        verify(repository).createSession(session.capture());
        assertEquals(ownerId, session.getValue().ownerId());
        assertEquals("private-media", session.getValue().bucket());
        assertEquals("INITIATED", session.getValue().status());
    }

    @Test
    void multipartPartUrlIsBoundToExactFinalPartLength() {
        UUID ownerId = UUID.randomUUID();
        UUID uploadId = UUID.randomUUID();
        UploadSession session = new UploadSession(
                uploadId, UUID.randomUUID(), ownerId, "private-media", "key", "multipart",
                "video/mp4", S3MediaStorage.MULTIPART_PART_SIZE_BYTES + 1L, CHECKSUM,
                "MULTIPART", "INITIATED", Instant.now().plusSeconds(300));
        when(repository.findOwnedSession(uploadId, ownerId)).thenReturn(Optional.of(session));
        when(storage.presignPart("key", "multipart", 2, 1)).thenReturn("https://s3/part");

        var response = service.presignPart(ownerId, uploadId, 2);

        assertEquals(1, response.contentLength());
        assertEquals("PUT", response.uploadMethod());
        assertEquals("https://s3/part", response.uploadUrl());
    }

    @Test
    void doesNotPresignUrlsForSessionsOwnedByAnotherUser() {
        UUID ownerId = UUID.randomUUID();
        UUID uploadId = UUID.randomUUID();

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class, () -> service.presignPart(ownerId, uploadId, 1));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }
}
