package in.india.social.reelsshortvideo.infrastructure.messaging;

import in.india.social.reelsshortvideo.infrastructure.persistence.ShortVideoRepository;
import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MediaReadyConsumer {
    private static final Logger LOG = LoggerFactory.getLogger(MediaReadyConsumer.class);
    private final ShortVideoRepository videos;
    private final ObjectMapper mapper;
    public MediaReadyConsumer(ShortVideoRepository videos, ObjectMapper mapper) { this.videos = videos; this.mapper = mapper; }

    @KafkaListener(topics = "${app.kafka.media-topic:media.events}", groupId = "${spring.kafka.consumer.group-id}")
    public void onMediaReady(String raw) throws java.io.IOException {
        JsonNode event = mapper.readTree(raw);
        if (event == null || !"MediaReady".equals(event.path("eventType").asText())) return;
        JsonNode payload = event.path("payload");
        String mediaId = payload.path("mediaId").asText(null);
        String jobId = payload.path("jobId").asText(null);
        JsonNode master = null;
        for (JsonNode variant : payload.path("variants")) {
            if ("VIDEO_HLS_MASTER".equals(variant.path("variantCode").asText())) { master = variant; break; }
        }
        if (mediaId == null || jobId == null || master == null) return;
        try {
            videos.markMediaReady(UUID.fromString(mediaId), UUID.fromString(jobId),
                    master.path("s3Key").asText(null), master.path("durationMs").isNumber()
                            ? master.path("durationMs").asInt() : null);
        } catch (IllegalArgumentException exception) {
            LOG.warn("Ignoring malformed MediaReady UUID fields");
        }
    }

}
