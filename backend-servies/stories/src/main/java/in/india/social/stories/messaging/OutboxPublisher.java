package in.india.social.stories.messaging;

import in.india.social.stories.repository.StoryRepository;
import in.india.social.stories.repository.StoryRepository.OutboxEvent;
import java.time.Clock;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class OutboxPublisher {
    private static final Logger logger = LoggerFactory.getLogger(OutboxPublisher.class);
    private final StoryRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final Clock clock;
    private final String topic;

    public OutboxPublisher(
            StoryRepository repository,
            KafkaTemplate<String, String> kafka,
            Clock clock,
            @Value("${app.kafka.story-events-topic}") String topic) {
        this.repository = repository;
        this.kafka = kafka;
        this.clock = clock;
        this.topic = topic;
    }

    @Scheduled(fixedDelay = 1000)
    public void publishPending() {
        for (OutboxEvent event : repository.pendingEvents(100)) {
            try {
                kafka.send(topic, event.aggregateId().toString(), event.payload()).get(10, TimeUnit.SECONDS);
                repository.markPublished(event.id(), clock.instant());
            } catch (Exception exception) {
                logger.warn("Outbox delivery failed for event {} ({}); it will be retried.",
                        event.id(), event.eventType(), exception);
                return;
            }
        }
    }
}
