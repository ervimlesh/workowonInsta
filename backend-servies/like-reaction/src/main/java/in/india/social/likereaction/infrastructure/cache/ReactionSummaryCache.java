package in.india.social.likereaction.infrastructure.cache;

import in.india.social.likereaction.controller.response.ReactionSummaryResponse;
import java.time.Duration;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class ReactionSummaryCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(ReactionSummaryCache.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public ReactionSummaryCache(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            @Value("${app.reaction.counter-cache-ttl-seconds:15}") long ttlSeconds) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        ttl = Duration.ofSeconds(Math.max(1, ttlSeconds));
    }

    public Optional<ReactionSummaryResponse> get(String postId) {
        try {
            String value = redis.opsForValue().get(key(postId));
            return value == null
                    ? Optional.empty()
                    : Optional.of(objectMapper.readValue(value, ReactionSummaryResponse.class));
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.warn("Reaction counter cache read failed for post {}", postId, exception);
            return Optional.empty();
        }
    }

    public void put(ReactionSummaryResponse summary) {
        try {
            redis.opsForValue().set(key(summary.postId()), objectMapper.writeValueAsString(summary), ttl);
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.warn("Reaction counter cache write failed for post {}", summary.postId(), exception);
        }
    }

    private String key(String postId) {
        return "reaction:summary:v1:" + postId;
    }
}
