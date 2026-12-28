package in.india.social.mediaprocessing.messaging;

import in.india.social.mediaprocessing.repository.ProcessingRepository;
import in.india.social.mediaprocessing.repository.ProcessingRepository.OutboxEvent;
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
public class ProcessingOutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProcessingOutboxPublisher.class);
    private final ProcessingRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String uploadTopic;
    private final int batchSize;

    public ProcessingOutboxPublisher(
            ProcessingRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.messaging.upload-events-topic:media.events}") String uploadTopic,
            @Value("${app.outbox.batch-size:50}") int batchSize) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.uploadTopic = uploadTopic;
        this.batchSize = Math.max(1, Math.min(batchSize, 500));
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        List<OutboxEvent> events = repository.findPendingOutbox(batchSize);
        for (OutboxEvent event : events) {
            try {
                String value = event.topic().equals(uploadTopic)
                        ? envelope(event)
                        : event.payload();
                kafkaTemplate.send(new ProducerRecord<>(
                                event.topic(), event.aggregateId().toString(), value))
                        .get(5, TimeUnit.SECONDS);
                repository.markPublished(event.id());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOGGER.error("Interrupted while publishing processing event {}", event.id(), exception);
                return;
            } catch (ExecutionException | TimeoutException | JacksonException exception) {
                LOGGER.error("Could not publish processing event {}; it will be retried", event.id(), exception);
                return;
            }
        }
    }

    private String envelope(OutboxEvent event) throws JacksonException {
        JsonNode payload = objectMapper.readTree(event.payload());
        return objectMapper.writeValueAsString(new EventEnvelope(
                event.id().toString(),
                event.aggregateId().toString(),
                event.eventType(),
                payload));
    }

    private record EventEnvelope(String eventId, String aggregateId, String eventType, JsonNode payload) {
    }
}
