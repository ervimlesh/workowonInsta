package in.india.social.feedtimeline.infrastructure.cache;

import in.india.social.feedtimeline.domain.FeedCandidate;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class FeedPageCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(FeedPageCache.class);
    private static final TypeReference<List<FeedCandidate>> CANDIDATES = new TypeReference<>() { };

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public FeedPageCache(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            @Value("${app.feed.cache-ttl-seconds:10}") long ttlSeconds) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(Math.max(1, ttlSeconds));
    }

    public Optional<List<FeedCandidate>> get(String userId, int limit) {
        try {
            String value = redis.opsForValue().get(key(userId, limit));
            return value == null ? Optional.empty() : Optional.of(objectMapper.readValue(value, CANDIDATES));
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.warn("Feed candidate cache read failed; using MySQL for user {}", userId, exception);
            return Optional.empty();
        }
    }

    public void put(String userId, int limit, List<FeedCandidate> candidates) {
        try {
            redis.opsForValue().set(key(userId, limit), objectMapper.writeValueAsString(candidates), ttl);
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.warn("Feed candidate cache write failed for user {}", userId, exception);
        }
    }

    private String key(String userId, int limit) {
        return "feed:candidates:v1:" + userId + ":" + limit;
    }
}
