package in.india.social.contentpost.messaging;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import in.india.social.contentpost.repository.ContentPostRepository;
import in.india.social.contentpost.repository.ContentPostRepository.OutboxEvent;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxPublisher.class);

    private final ContentPostRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final int batchSize;

    public OutboxPublisher(
            ContentPostRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.outbox.batch-size:50}") int batchSize) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.batchSize = Math.max(1, Math.min(batchSize, 500));
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {
        List<OutboxEvent> events = repository.findPendingOutbox(batchSize);
        for (OutboxEvent event : events) {
            try {
                String envelope = eventEnvelope(event);
                ProducerRecord<String, String> record =
                        new ProducerRecord<>("content.events", event.aggregateId(), envelope);
                kafkaTemplate.send(record).get(5, TimeUnit.SECONDS);
                repository.markOutboxPublished(event.id());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                LOGGER.error("Interrupted while publishing content event {}", event.id(), exception);
                return;
            } catch (ExecutionException | TimeoutException | JacksonException exception) {
                LOGGER.error("Could not publish content event {}; it will be retried", event.id(), exception);
                return;
            }
        }
    }

    private String eventEnvelope(OutboxEvent event) throws JacksonException {
        JsonNode payload = objectMapper.readTree(event.payload());
        return objectMapper.writeValueAsString(new EventEnvelope(
                event.id(), event.aggregateId(), event.eventType(), payload));
    }

    private record EventEnvelope(String eventId, String aggregateId, String eventType, JsonNode payload) {
    }
}
