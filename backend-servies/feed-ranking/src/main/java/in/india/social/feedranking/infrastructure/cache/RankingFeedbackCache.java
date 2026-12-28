package in.india.social.feedranking.infrastructure.cache;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class RankingFeedbackCache {
    private static final Logger LOGGER = LoggerFactory.getLogger(RankingFeedbackCache.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final Duration ttl;

    public RankingFeedbackCache(
            StringRedisTemplate redis,
            ObjectMapper objectMapper,
            @Value("${app.ranking.feedback-cache-ttl-days:30}") long ttlDays) {
        this.redis = redis;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofDays(Math.max(1, ttlDays));
    }

    public double signal(UUID userId, UUID postId) {
        try {
            String value = redis.opsForValue().get(key(userId, postId));
            return value == null ? 0 : Double.parseDouble(value);
        } catch (DataAccessException | NumberFormatException exception) {
            LOGGER.warn("Could not read online ranking feedback for user {} and post {}", userId, postId, exception);
            return 0;
        }
    }

    public void update(UUID userId, UUID postId, double delta) {
        try {
            String key = key(userId, postId);
            redis.opsForValue().increment(key, delta);
            redis.expire(key, ttl);
        } catch (DataAccessException exception) {
            LOGGER.error("Could not update online ranking feedback for user {} and post {}", userId, postId, exception);
        }
    }

    public void invalidatePreferences(UUID userId) {
        try {
            redis.delete("ranking:preferences:" + userId);
        } catch (DataAccessException exception) {
            LOGGER.error("Could not invalidate online preferences for user {}", userId, exception);
        }
    }

    public UserPreferences preferences(UUID userId) {
        try {
            String value = redis.opsForValue().get(preferenceKey(userId));
            return value == null ? UserPreferences.empty() : objectMapper.readValue(value, UserPreferences.class);
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.warn("Could not read cached ranking preferences for user {}", userId, exception);
            return UserPreferences.empty();
        }
    }

    public void storePreferences(UUID userId, UserPreferences preferences) {
        try {
            redis.opsForValue().set(preferenceKey(userId), objectMapper.writeValueAsString(preferences), ttl);
        } catch (DataAccessException | JacksonException exception) {
            LOGGER.error("Could not cache ranking preferences for user {}", userId, exception);
        }
    }

    private String key(UUID userId, UUID postId) {
        return "ranking:feedback:v1:" + userId + ":" + postId;
    }

    private String preferenceKey(UUID userId) {
        return "ranking:preferences:" + userId;
    }

    public record UserPreferences(List<String> languages, List<String> topics, String localityCode) {
        public UserPreferences {
            languages = List.copyOf(languages);
            topics = List.copyOf(topics);
        }

        public static UserPreferences empty() {
            return new UserPreferences(List.of(), List.of(), null);
        }
    }
}
