package in.india.social.contentpost.business;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class MediaReadinessClient {
    private final RestClient restClient;

    public MediaReadinessClient(
            RestClient.Builder builder,
            @Value("${app.services.media-upload-url}") String serviceUrl) {
        this.restClient = builder.baseUrl(serviceUrl).build();
    }

    public void requireReady(List<String> mediaIds, String bearerToken) {
        for (String mediaId : mediaIds) {
            try {
                Readiness readiness = restClient.get()
                        .uri("/api/v1/media-upload/{mediaId}/readiness", mediaId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                        .retrieve()
                        .body(Readiness.class);
                if (readiness == null || !"READY".equals(readiness.status())) {
                    throw new ContentPostException(ContentPostException.Reason.MEDIA_NOT_READY);
                }
            } catch (ContentPostException exception) {
                throw exception;
            } catch (RestClientException exception) {
                throw new ContentPostException(ContentPostException.Reason.SERVICE_UNAVAILABLE);
            }
        }
    }

    private record Readiness(String mediaId, String status) {
    }
}
