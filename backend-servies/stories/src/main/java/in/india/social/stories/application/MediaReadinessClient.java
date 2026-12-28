package in.india.social.stories.application;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Component
public class MediaReadinessClient {
    private final RestClient client;

    public MediaReadinessClient(
            RestClient.Builder builder,
            @Value("${app.media-upload.url}") String mediaUploadUrl) {
        this.client = builder.baseUrl(mediaUploadUrl).build();
    }

    public void requireReady(UUID mediaId, String bearerToken) {
        final MediaStatus status;
        try {
            status = client.get()
                    .uri("/api/v1/media-upload/{mediaId}/status", mediaId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .body(MediaStatus.class);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Media readiness service is unavailable.", exception);
        }
        if (status == null || !mediaId.toString().equalsIgnoreCase(status.mediaId())) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Media service returned an invalid status response.");
        }
        if (!"READY".equalsIgnoreCase(status.status())
                || !"CLEAN".equalsIgnoreCase(status.scanStatus())
                || !"PUBLISHED".equalsIgnoreCase(status.lifecycleStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "Story media must be READY, CLEAN, and PUBLISHED.");
        }
    }

    public record MediaStatus(
            String mediaId,
            String status,
            String scanStatus,
            String lifecycleStatus,
            String mimeType,
            long sizeBytes,
            String checksumSha256,
            java.time.Instant createdAt) {
    }
}
