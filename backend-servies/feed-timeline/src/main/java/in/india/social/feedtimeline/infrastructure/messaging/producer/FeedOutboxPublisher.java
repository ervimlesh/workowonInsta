package in.india.social.feedtimeline.infrastructure.messaging.producer;

import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository;
import in.india.social.feedtimeline.infrastructure.persistence.repository.FeedRepository.OutboxEvent;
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
public class FeedOutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(FeedOutboxPublisher.class);

    private final FeedRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final String topic;
    private final int batchSize;
    private final long timeoutSeconds;

    public FeedOutboxPublisher(
            FeedRepository repository,
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper,
            @Value("${app.messaging.feed-topic:feed.events}") String topic,
            @Value("${app.outbox.batch-size:100}") int batchSize,
            @Value("${app.outbox.publish-timeout-seconds:5}") long timeoutSeconds) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.topic = topic;
        this.batchSize = Math.max(1, Math.min(batchSize, 500));
        this.timeoutSeconds = Math.max(1, timeoutSeconds);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        List<OutboxEvent> events = repository.findPendingOutbox(batchSize);
        for (OutboxEvent event : events) {
            try {
                String envelope = envelope(event);
                kafkaTemplate.send(new ProducerRecord<>(topic, event.aggregateId().toString(), envelope))
                        .get(timeoutSeconds, TimeUnit.SECONDS);
                repository.markOutboxPublished(event.id());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                repository.incrementOutboxAttempts(event.id());
                LOGGER.error("Interrupted while publishing feed event {}", event.id(), exception);
                return;
            } catch (ExecutionException | TimeoutException | JacksonException exception) {
                repository.incrementOutboxAttempts(event.id());
                LOGGER.error("Could not publish feed event {}; it will be retried", event.id(), exception);
                return;
            }
        }
    }

    private String envelope(OutboxEvent event) throws JacksonException {
        JsonNode payload = objectMapper.readTree(event.payload());
        return objectMapper.writeValueAsString(new EventEnvelope(
                event.id().toString(), event.aggregateId().toString(), event.eventType(), payload));
    }

    private record EventEnvelope(String eventId, String aggregateId, String eventType, JsonNode payload) {
    }
}
