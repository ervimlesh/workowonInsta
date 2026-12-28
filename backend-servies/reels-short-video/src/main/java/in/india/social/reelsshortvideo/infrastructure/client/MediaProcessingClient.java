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
public class MediaProcessingClient {
    private static final Logger LOG = LoggerFactory.getLogger(MediaProcessingClient.class);
    private final RestClient client;

    public MediaProcessingClient(RestClient.Builder builder,
            @Value("${app.media-processing-url}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
    }

    public ProcessingJob status(String jobId, String bearerToken) {
        try {
            return client.get().uri("/api/v1/media-processing/jobs/{jobId}", jobId)
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve().body(ProcessingJob.class);
        } catch (HttpStatusCodeException exception) {
            LOG.warn("Media Processing rejected job lookup for jobId={} with status={}",
                    jobId, exception.getStatusCode());
            HttpStatus status = exception.getStatusCode().is4xxClientError()
                    ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.BAD_GATEWAY;
            throw new ShortVideoException(status,
                    "Media Processing job lookup failed (" + exception.getStatusCode().value() + ").", exception);
        } catch (ResourceAccessException exception) {
            LOG.error("Media Processing is unavailable while checking jobId={}", jobId, exception);
            throw new ShortVideoException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Media Processing status service is unavailable.", exception);
        }
    }

    public record ProcessingJob(String jobId, String mediaId, String jobType, String status,
            int attemptCount, String nextAttemptAt, String startedAt, String completedAt, String errorCode) {
        public boolean completedFor(String requestedJobId, String requestedMediaId) {
            return requestedJobId.equals(jobId) && requestedMediaId.equals(mediaId)
                    && "VIDEO".equalsIgnoreCase(jobType) && "COMPLETED".equalsIgnoreCase(status);
        }
    }
}
