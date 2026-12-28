package in.india.social.reelsshortvideo.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxPublisher {
    private final JdbcTemplate jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;
    public OutboxPublisher(JdbcTemplate jdbc, KafkaTemplate<String, String> kafka, ObjectMapper mapper) {
        this.jdbc = jdbc; this.kafka = kafka; this.mapper = mapper;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-ms:1000}")
    public void publishBatch() {
        for (Outbox row : claim()) {
            try {
                var envelope = mapper.createObjectNode();
                envelope.put("eventId", row.id());
                envelope.put("aggregateId", row.aggregateId());
                envelope.put("eventType", row.eventType());
                envelope.set("payload", mapper.readTree(row.payload()));
                kafka.send(row.topic(), row.aggregateId(), mapper.writeValueAsString(envelope)).get();
                jdbc.update("UPDATE short_video_outbox SET published_at = UTC_TIMESTAMP(3), attempts = attempts + 1 WHERE id = UUID_TO_BIN(?) AND published_at IS NULL", row.id());
            } catch (Exception exception) {
                jdbc.update("UPDATE short_video_outbox SET attempts = attempts + 1, next_attempt_at = UTC_TIMESTAMP(3) + INTERVAL LEAST(attempts + 1, 60) SECOND, last_error = LEFT(?, 1000) WHERE id = UUID_TO_BIN(?) AND published_at IS NULL", exception.getMessage(), row.id());
            }
        }
    }

    @Transactional
    protected java.util.List<Outbox> claim() {
        return jdbc.query("SELECT BIN_TO_UUID(id) id, BIN_TO_UUID(aggregate_id) aggregate_id, topic, event_type, payload FROM short_video_outbox WHERE published_at IS NULL AND next_attempt_at <= UTC_TIMESTAMP(3) ORDER BY created_at LIMIT 50",
                (rs, row) -> new Outbox(rs.getString("id"), rs.getString("aggregate_id"), rs.getString("topic"), rs.getString("event_type"), rs.getString("payload")));
    }
    private record Outbox(String id, String aggregateId, String topic, String eventType, String payload) {}
}
