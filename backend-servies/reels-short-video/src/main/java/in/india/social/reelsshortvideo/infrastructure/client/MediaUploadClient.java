package in.india.social.reelsshortvideo.infrastructure.client;

import in.india.social.reelsshortvideo.domain.ShortVideoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Component
public class MediaUploadClient {
    private static final Logger LOG = LoggerFactory.getLogger(MediaUploadClient.class);
    private final RestClient client;

    public MediaUploadClient(RestClient.Builder builder, @Value("${app.media-upload-url}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public MediaStatus status(String mediaId, String bearerToken) {
        try {
            return client.get().uri("/api/v1/media-upload/{mediaId}/status", mediaId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve().body(MediaStatus.class);
        } catch (HttpStatusCodeException exception) {
            LOG.warn("Media Upload rejected readiness lookup for mediaId={} with status={}",
                    mediaId, exception.getStatusCode());
            HttpStatus status = exception.getStatusCode().is4xxClientError()
                    ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.BAD_GATEWAY;
            throw new ShortVideoException(status,
                    "Media Upload status lookup failed (" + exception.getStatusCode().value() + ").", exception);
        } catch (ResourceAccessException exception) {
            LOG.error("Media Upload is unavailable while checking mediaId={}", mediaId, exception);
            throw new ShortVideoException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Media Upload status service is unavailable.", exception);
        }
    }

    public record MediaStatus(String mediaId, String status, String scanStatus, String lifecycleStatus,
            String mimeType, long sizeBytes, String checksumSha256, String createdAt) {
        public boolean isReadyVideo(String requestedMediaId) {
            return requestedMediaId.equals(mediaId)
                    && "READY".equalsIgnoreCase(status)
                    && "CLEAN".equalsIgnoreCase(scanStatus)
                    && "PUBLISHED".equalsIgnoreCase(lifecycleStatus)
                    && mimeType != null && mimeType.toLowerCase().startsWith("video/");
        }
    }
}
