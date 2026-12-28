package in.india.social.apigateway.business;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {
    private final StringRedisTemplate redis;
    private final RedisScript<Long> tokenBucketScript;
    private final int capacity;
    private final double refillPerSecond;
    private final int ipCapacity;
    private final double ipRefillPerSecond;

    public RateLimitInterceptor(
            StringRedisTemplate redis,
            RedisScript<Long> tokenBucketScript,
            @Value("${app.rate-limit.capacity:60}") int capacity,
            @Value("${app.rate-limit.refill-per-second:1}") double refillPerSecond,
            @Value("${app.rate-limit.ip-capacity:180}") int ipCapacity,
            @Value("${app.rate-limit.ip-refill-per-second:3}") double ipRefillPerSecond) {
        this.redis = redis;
        this.tokenBucketScript = tokenBucketScript;
        this.capacity = Math.max(1, capacity);
        this.refillPerSecond = Math.max(0.1, refillPerSecond);
        this.ipCapacity = Math.max(1, ipCapacity);
        this.ipRefillPerSecond = Math.max(0.1, ipRefillPerSecond);
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) throws IOException {
        String subject = request.getRemoteAddr();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            String userId = jwt.getClaimAsString("userId");
            if (userId != null && !userId.isBlank()) subject = userId;
        }
        String[] pathSegments = request.getRequestURI().split("/");
        String route = pathSegments.length > 3 ? pathSegments[3] : "root";
        String userKey = "gateway:bucket:user:" + route + ":" + sha256(subject);
        String ipKey = "gateway:bucket:ip:" + route + ":" + sha256(request.getRemoteAddr());
        final Long userAllowed;
        final Long ipAllowed;
        try {
            userAllowed = executeBucket(userKey, capacity, refillPerSecond);
            ipAllowed = executeBucket(ipKey, ipCapacity, ipRefillPerSecond);
        } catch (DataAccessException exception) {
            return unavailable(response);
        }
        if (userAllowed == null || ipAllowed == null) return unavailable(response);
        if (userAllowed == 0L || ipAllowed == 0L) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType("application/json");
            response.setHeader("Retry-After", "1");
            response.getWriter().write("{\"message\":\"Request rate limit exceeded.\"}");
            return false;
        }
        return true;
    }

    private Long executeBucket(String key, int bucketCapacity, double refillRate) {
        return redis.execute(
                tokenBucketScript,
                List.of(key),
                Integer.toString(bucketCapacity),
                Double.toString(refillRate),
                "120000");
    }

    private boolean unavailable(HttpServletResponse response) throws IOException {
        response.setStatus(HttpStatus.SERVICE_UNAVAILABLE.value());
        response.setContentType("application/json");
        response.getWriter().write("{\"message\":\"Rate limiting is temporarily unavailable.\"}");
        return false;
    }

    private String sha256(String subject) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(subject.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
