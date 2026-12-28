package in.india.social.mediaupload.messaging;

import static org.mockito.Mockito.verify;

import in.india.social.mediaupload.business.S3MediaUploadService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class MediaScanResultConsumerTest {
    @Mock
    private S3MediaUploadService uploadService;

    @Test
    void handsAValidScanResultToTheApplicationService() throws Exception {
        UUID mediaId = UUID.randomUUID();
        MediaScanResultConsumer consumer = new MediaScanResultConsumer(
                uploadService, JsonMapper.builder().build());

        consumer.onScanResult("{\"mediaId\":\"" + mediaId + "\",\"scanStatus\":\"CLEAN\"}");

        verify(uploadService).applyScanResult(mediaId, "CLEAN", null);
    }
}
