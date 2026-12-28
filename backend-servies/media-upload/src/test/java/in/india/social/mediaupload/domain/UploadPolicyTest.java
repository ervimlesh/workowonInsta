package in.india.social.mediaupload.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class UploadPolicyTest {
    private final UploadPolicy policy = new UploadPolicy(5L * 1024 * 1024 * 1024, 100L * 1024 * 1024);
    private final String checksum = "a".repeat(64);

    @Test
    void selectsMultipartAtConfiguredThresholdAndNormalizesMetadata() {
        var result = policy.validate("VIDEO/MP4", 100L * 1024 * 1024, checksum, null);

        assertEquals("video/mp4", result.mimeType());
        assertEquals("MULTIPART", result.uploadMode());
        assertEquals(checksum, result.checksumSha256());
    }

    @Test
    void rejectsUnsupportedMimeTypeAndMalformedChecksum() {
        assertThrows(ResponseStatusException.class,
                () -> policy.validate("application/octet-stream", 10, checksum, "SIMPLE"));
        assertThrows(ResponseStatusException.class,
                () -> policy.validate("image/png", 10, "invalid", "SIMPLE"));
    }
}
