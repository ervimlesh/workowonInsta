package in.india.social.mediaupload.messaging;

import in.india.social.mediaupload.business.S3MediaUploadService;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class MediaScanResultConsumer {
    private final S3MediaUploadService uploadService;
    private final ObjectMapper objectMapper;

    public MediaScanResultConsumer(S3MediaUploadService uploadService, ObjectMapper objectMapper) {
        this.uploadService = uploadService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "${app.messaging.scan-result-topic:media.processing.results}")
    public void onScanResult(String eventPayload) throws tools.jackson.core.JacksonException {
        ScanResult event = objectMapper.readValue(eventPayload, ScanResult.class);
        if (event.mediaId() == null || event.scanStatus() == null) {
            throw new IllegalArgumentException("Media scan result must include mediaId and scanStatus.");
        }
        uploadService.applyScanResult(
                UUID.fromString(event.mediaId()), event.scanStatus(), event.reason());
    }

    private record ScanResult(String mediaId, String scanStatus, String reason) {
    }
}
