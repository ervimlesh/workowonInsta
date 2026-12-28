package in.india.social.apigateway.business;

import in.india.social.apigateway.config.RequestContextFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.Enumeration;
import java.util.Comparator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GatewayProxy {
    private static final Logger LOGGER = LoggerFactory.getLogger(GatewayProxy.class);
    private static final Set<String> HOP_BY_HOP_HEADERS = Set.of(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization",
            "te", "trailer", "transfer-encoding", "upgrade", "host", "content-length",
            "x-user-id", "x-roles");

    private final RestClient restClient;
    private final Map<String, String> routes;

    public GatewayProxy(
            RestClient.Builder builder,
            @Value("${app.gateway.identity-profile-url}") String identityProfileUrl,
            @Value("${app.gateway.social-graph-url}") String socialGraphUrl,
            @Value("${app.gateway.content-post-url}") String contentPostUrl,
            @Value("${app.gateway.media-upload-url}") String mediaUploadUrl,
            @Value("${app.gateway.media-processing-url}") String mediaProcessingUrl,
            @Value("${app.gateway.trust-safety-url}") String trustSafetyUrl,
            @Value("${app.gateway.comment-url:http://localhost:8089}") String commentUrl,
            @Value("${app.gateway.like-reaction-url:http://localhost:8088}") String likeReactionUrl,
            @Value("${app.gateway.share-save-url:http://localhost:8090}") String shareSaveUrl,
            @Value("${app.gateway.feed-timeline-url:http://localhost:8086}") String feedTimelineUrl,
            @Value("${app.gateway.feed-ranking-url:http://localhost:8087}") String feedRankingUrl,
            @Value("${app.gateway.search-discovery-url:http://localhost:8092}") String searchDiscoveryUrl,
            @Value("${app.gateway.notification-url:http://localhost:8093}") String notificationUrl,
            @Value("${app.gateway.realtime-gateway-url:http://localhost:8094}") String realtimeGatewayUrl,
            @Value("${app.gateway.direct-messaging-url:http://localhost:8095}") String directMessagingUrl,
            @Value("${app.gateway.stories-url:http://localhost:8096}") String storiesUrl,
            @Value("${app.gateway.short-video-url:http://localhost:8097}") String shortVideoUrl,
            @Value("${app.gateway.community-url:http://localhost:8098}") String communityUrl,
            @Value("${app.gateway.hashtag-url:http://localhost:8091}") String hashtagUrl) {
        this.restClient = builder.build();
        this.routes = Map.ofEntries(
                Map.entry("/api/v1/identity-profile/", identityProfileUrl),
                Map.entry("/api/v1/social-graph/", socialGraphUrl),
                Map.entry("/api/v1/posts/", contentPostUrl),
                Map.entry("/api/v1/me/", contentPostUrl),
                Map.entry("/api/v1/users/", contentPostUrl),
                Map.entry("/api/v1/content-post/", contentPostUrl),
                Map.entry("/api/v1/media-upload/", mediaUploadUrl),
                Map.entry("/api/v1/media-processing/", mediaProcessingUrl),
                Map.entry("/api/v1/trust-safety/", trustSafetyUrl),
                Map.entry("/api/v1/comments/", commentUrl),
                Map.entry("/api/v1/comment/", commentUrl),
                Map.entry("/api/v1/reactions/", likeReactionUrl),
                Map.entry("/api/v1/like-reaction/", likeReactionUrl),
                Map.entry("/api/v1/collections/", shareSaveUrl),
                Map.entry("/api/v1/shares", shareSaveUrl),
                Map.entry("/api/v1/share-save/", shareSaveUrl),
                Map.entry("/api/v1/users/me/saved", shareSaveUrl),
                Map.entry("/api/v1/feed/", feedTimelineUrl),
                Map.entry("/api/v1/feed-timeline/", feedTimelineUrl),
                Map.entry("/api/v1/recommendations/", feedRankingUrl),
                Map.entry("/api/v1/feed-ranking/", feedRankingUrl),
                Map.entry("/api/v1/search/", searchDiscoveryUrl),
                Map.entry("/api/v1/discovery/", searchDiscoveryUrl),
                Map.entry("/api/v1/search-discovery/", searchDiscoveryUrl),
                Map.entry("/api/v1/notification/", notificationUrl),
                Map.entry("/api/v1/direct-messaging/", directMessagingUrl),
                Map.entry("/api/v1/realtime-gateway/", realtimeGatewayUrl),
                Map.entry("/api/v1/stories/", storiesUrl),
                Map.entry("/api/v1/videos/", shortVideoUrl),
                Map.entry("/api/v1/video-sounds/", shortVideoUrl),
                Map.entry("/api/v1/community-local-hub/", communityUrl),
                Map.entry("/api/v1/hashtag-topic/", hashtagUrl));
    }

    public ResponseEntity<byte[]> forward(HttpServletRequest request, byte[] body) {
        String path = request.getRequestURI();
        String targetBase = routeFor(path);
        URI target = UriComponentsBuilder.fromUriString(targetBase)
                .path(path)
                .query(request.getQueryString())
                .build(true)
                .toUri();
        String requestId = (String) request.getAttribute(RequestContextFilter.REQUEST_ID_ATTRIBUTE);
        try {
            RestClient.RequestBodySpec upstreamRequest = restClient.method(HttpMethod.valueOf(request.getMethod()))
                    .uri(target)
                    .headers(headers -> copyRequestHeaders(request, headers, requestId));
            if (body != null && body.length > 0) upstreamRequest.body(body);
            return upstreamRequest.exchange((clientRequest, clientResponse) -> {
                        HttpHeaders responseHeaders = new HttpHeaders();
                        clientResponse.getHeaders().forEach((name, values) -> {
                            if (!HOP_BY_HOP_HEADERS.contains(name.toLowerCase(Locale.ROOT))) {
                                responseHeaders.put(name, values);
                            }
                        });
                        if (requestId != null) responseHeaders.set("X-Request-ID", requestId);
                        try {
                            byte[] responseBody = clientResponse.getBody().readAllBytes();
                            return ResponseEntity.status(clientResponse.getStatusCode())
                                    .headers(responseHeaders)
                                    .body(responseBody);
                        } catch (java.io.IOException exception) {
                            throw new UncheckedIOException(exception);
                        }
                    });
        } catch (UncheckedIOException exception) {
            LOGGER.error("Could not read upstream response for request {}", requestId, exception);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Upstream response could not be read.", exception);
        } catch (RestClientException exception) {
            LOGGER.error("Upstream request failed for request {}", requestId, exception);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The requested service is unavailable.", exception);
        }
    }

    private String routeFor(String path) {
        if (path.startsWith("/api/v1/posts/")) {
            if (path.contains("/comments")) return routes.get("/api/v1/comments/");
            if (path.contains("/reaction")) return routes.get("/api/v1/reactions/");
            if (path.contains("/save") || path.contains("/collection")) return routes.get("/api/v1/collections/");
        }
        String normalizedPath = path.endsWith("/") ? path : path + "/";
        return routes.entrySet().stream()
                .filter(route -> normalizedPath.startsWith(route.getKey())
                        || (route.getKey().equals("/api/v1/posts/") && path.equals("/api/v1/posts")))
                .max(Comparator.comparingInt(route -> route.getKey().length()))
                .map(Map.Entry::getValue)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No route is registered."));
    }

    private void copyRequestHeaders(HttpServletRequest request, HttpHeaders headers, String requestId) {
        Enumeration<String> names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            if (HOP_BY_HOP_HEADERS.contains(name.toLowerCase(Locale.ROOT))) continue;
            Enumeration<String> values = request.getHeaders(name);
            while (values.hasMoreElements()) headers.add(name, values.nextElement());
        }
        if (requestId != null) headers.set("X-Request-ID", requestId);
    }
}
