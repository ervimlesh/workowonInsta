package in.india.social.mediaprocessing.messaging;

import in.india.social.mediaprocessing.domain.MediaProcessingPolicy;
import in.india.social.mediaprocessing.domain.ProcessingException;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.repository.ProcessingRepository;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class MediaUploadCompletedConsumer {
    private final ObjectMapper objectMapper;
    private final MediaProcessingPolicy policy;
    private final ProcessingRepository repository;

    public MediaUploadCompletedConsumer(
            ObjectMapper objectMapper,
            MediaProcessingPolicy policy,
            ProcessingRepository repository) {
        this.objectMapper = objectMapper;
        this.policy = policy;
        this.repository = repository;
    }

    @KafkaListener(topics = "${app.messaging.upload-events-topic:media.events}")
    public void onEvent(String message) throws tools.jackson.core.JacksonException {
        JsonNode event = objectMapper.readTree(message);
        if (!"MediaUploadCompleted".equals(event.path("eventType").asString())) {
            return;
        }
        JsonNode payload = event.path("payload");
        UUID mediaId = parseUuid(payload.path("mediaId").asString(), "mediaId");
        UUID ownerId = parseUuid(payload.path("ownerId").asString(), "ownerId");
        String bucket = payload.path("s3Bucket").asString();
        String objectKey = payload.path("s3ObjectKey").asString();
        String mimeType = payload.path("mimeType").asString();
        long sizeBytes = payload.path("sizeBytes").asLong(-1);
        String checksum = payload.path("checksumSha256").asString();

        policy.validateUploadEvent(mediaId, ownerId, bucket, objectKey, mimeType, sizeBytes, checksum);
        repository.enqueue(new ProcessingJob(
                UUID.randomUUID(),
                mediaId,
                policy.jobType(mimeType),
                "QUEUED",
                0,
                bucket,
                objectKey,
                mimeType,
                sizeBytes,
                checksum.toLowerCase(java.util.Locale.ROOT),
                null,
                null,
                null,
                null));
    }

    private UUID parseUuid(String value, String field) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ProcessingException("INVALID_UPLOAD_EVENT", "Upload event has an invalid " + field + ".", true, exception);
        }
    }
}
