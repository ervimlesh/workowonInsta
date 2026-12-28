package in.india.social.mediaprocessing.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class MediaProcessingPolicyTest {
    private final MediaProcessingPolicy policy = new MediaProcessingPolicy(10_000);
    private final UUID mediaId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    @Test
    void classifiesImagesAndVideosAndChecksOwnerScopedObjectKey() {
        assertEquals("IMAGE", policy.jobType("image/png"));
        assertEquals("VIDEO", policy.jobType("video/mp4"));

        policy.validateUploadEvent(
                mediaId, ownerId, "source-bucket", ownerId + "/" + mediaId,
                "image/png", 100, "a".repeat(64));
    }

    @Test
    void rejectsUnsupportedTypesAndKeysOutsideTheUploadOwnerPrefix() {
        assertThrows(ProcessingException.class, () -> policy.jobType("application/zip"));
        assertThrows(ProcessingException.class, () -> policy.validateUploadEvent(
                mediaId, ownerId, "source-bucket", "somebody-elses/object",
                "image/png", 100, "a".repeat(64)));
    }
}
