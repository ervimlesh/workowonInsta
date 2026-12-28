package in.india.social.comment.infrastructure.messaging.producer;

import in.india.social.comment.infrastructure.persistence.repository.CommentRepository;
import in.india.social.comment.infrastructure.persistence.repository.CommentRepository.OutboxEvent;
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
public class CommentOutboxPublisher {
    private static final Logger LOGGER = LoggerFactory.getLogger(CommentOutboxPublisher.class);

    private final CommentRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    private final String topic;
    private final int batchSize;
    private final long timeoutSeconds;

    public CommentOutboxPublisher(
            CommentRepository repository,
            KafkaTemplate<String, String> kafka,
            ObjectMapper mapper,
            @Value("${app.messaging.events-topic}") String topic,
            @Value("${app.outbox.batch-size:100}") int batchSize,
            @Value("${app.outbox.publish-timeout-seconds:5}") long timeoutSeconds) {
        this.repository = repository;
        this.kafka = kafka;
        this.mapper = mapper;
        this.topic = topic;
        this.batchSize = Math.max(1, Math.min(batchSize, 500));
        this.timeoutSeconds = Math.max(1, timeoutSeconds);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPending() {
        for (OutboxEvent event : repository.pendingOutbox(batchSize)) {
            try {
                JsonNode payload = mapper.readTree(event.payload());
                String envelope = mapper.writeValueAsString(
                        new EventEnvelope(event.id().toString(), event.aggregateId().toString(), event.eventType(), payload));
                kafka.send(new ProducerRecord<>(topic, event.aggregateId().toString(), envelope))
                        .get(timeoutSeconds, TimeUnit.SECONDS);
                repository.markPublished(event.id());
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                repository.recordPublishFailure(event.id());
                LOGGER.error("Interrupted publishing comment event {}", event.id(), exception);
                return;
            } catch (ExecutionException | TimeoutException | JacksonException exception) {
                repository.recordPublishFailure(event.id());
                LOGGER.error("Could not publish comment event {}; it will be retried", event.id(), exception);
                return;
            }
        }
    }

    private record EventEnvelope(String eventId, String aggregateId, String eventType, JsonNode payload) {
    }
}
