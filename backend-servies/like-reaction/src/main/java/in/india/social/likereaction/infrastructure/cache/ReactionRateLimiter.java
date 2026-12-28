package in.india.social.likereaction.infrastructure.cache;

import in.india.social.likereaction.domain.ReactionException;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataAccessException;

@Component
public class ReactionRateLimiter {
    private static final DefaultRedisScript<Long> RATE_LIMIT_SCRIPT = new DefaultRedisScript<>("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then
              redis.call('EXPIRE', KEYS[1], ARGV[1])
            end
            return count
            """, Long.class);

    private final StringRedisTemplate redis;
    private final int maxMutations;
    private final int windowSeconds;

    public ReactionRateLimiter(
            StringRedisTemplate redis,
            @Value("${app.rate-limit.max-mutations:20}") int maxMutations,
            @Value("${app.rate-limit.window-seconds:60}") int windowSeconds) {
        this.redis = redis;
        this.maxMutations = Math.max(1, maxMutations);
        this.windowSeconds = Math.max(1, windowSeconds);
    }

    public void requireAllowed(UUID userId, UUID postId) {
        try {
            Long count = redis.execute(
                    RATE_LIMIT_SCRIPT,
                    List.of("reaction:rate:v1:" + userId + ":" + postId),
                    Integer.toString(windowSeconds));
            if (count == null) {
                throw new ReactionException(HttpStatus.SERVICE_UNAVAILABLE, "Reaction rate limiter returned no result.");
            }
            if (count > maxMutations) {
                throw new ReactionException(HttpStatus.TOO_MANY_REQUESTS, "Reaction changes are temporarily rate limited.");
            }
        } catch (DataAccessException exception) {
            throw new ReactionException(HttpStatus.SERVICE_UNAVAILABLE, "Reaction rate limiter is unavailable.", exception);
        }
    }
}
