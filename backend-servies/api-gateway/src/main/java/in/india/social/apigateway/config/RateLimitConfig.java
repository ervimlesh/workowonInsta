package in.india.social.apigateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

@Configuration
public class RateLimitConfig {
    @Bean
    RedisScript<Long> tokenBucketScript() {
        return new DefaultRedisScript<>("""
                local values = redis.call('HMGET', KEYS[1], 'tokens', 'last_refill')
                local capacity = tonumber(ARGV[1])
                local refill_rate = tonumber(ARGV[2])
                local ttl = tonumber(ARGV[3])
                local clock = redis.call('TIME')
                local now = tonumber(clock[1]) * 1000 + math.floor(tonumber(clock[2]) / 1000)
                local tokens = tonumber(values[1]) or capacity
                local last_refill = tonumber(values[2]) or now
                tokens = math.min(capacity, tokens + math.max(0, now - last_refill) * refill_rate / 1000)
                local allowed = 0
                if tokens >= 1 then
                    tokens = tokens - 1
                    allowed = 1
                end
                redis.call('HSET', KEYS[1], 'tokens', tokens, 'last_refill', now)
                redis.call('PEXPIRE', KEYS[1], ttl)
                return allowed
                """, Long.class);
    }
}
