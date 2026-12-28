package in.india.social.mediaupload.messaging;

import in.india.social.mediaupload.repository.MediaUploadRepository;
import in.india.social.mediaupload.repository.MediaUploadRepository.OutboxEvent;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class MediaUploadOutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(MediaUploadOutboxPublisher.class);

    private final MediaUploadRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final int batchSize;

    public MediaUploadOutboxPublisher(
            MediaUploadRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.messaging.media-events-topic:media.events}") String topic,
            @Value("${app.outbox.batch-size:50}") int batchSize) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
        this.batchSize = Math.max(1, Math.min(batchSize, 500));
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        List<OutboxEvent> events = repository.findPendingOutbox(batchSize);
        for (OutboxEvent event : events) {
            try {
                JsonNode payload = objectMapper.readTree(event.payload());
                String envelope = objectMapper.writeValueAsString(
                        new EventEnvelope(event.id().toString(), event.aggregateId().toString(), event.eventType(), payload));
                kafkaTemplate.send(new ProducerRecord<>(topic, event.aggregateId().toString(), envelope))
                        .get(5, TimeUnit.SECONDS);
                repository.markOutboxPublished(event.id());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOGGER.error("Interrupted while publishing media event {}", event.id(), exception);
                return;
            } catch (ExecutionException | TimeoutException | JacksonException exception) {
                LOGGER.error("Could not publish media event {}; it will be retried", event.id(), exception);
                return;
            }
        }
    }

    private record EventEnvelope(String eventId, String aggregateId, String eventType, JsonNode payload) {
    }
}
