package in.india.social.contentpost.business;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class IdentityProfileClient {
    private final RestClient restClient;

    public IdentityProfileClient(
            RestClient.Builder builder,
            @Value("${app.services.identity-profile-url}") String serviceUrl) {
        this.restClient = builder.baseUrl(serviceUrl).build();
    }

    public void requireActiveUsers(List<String> userIds, String bearerToken) {
        if (userIds.isEmpty()) return;
        try {
            UserProfile[] profiles = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/api/v1/identity-profile/user/profiles")
                            .queryParam("ids", userIds.toArray())
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken)
                    .retrieve()
                    .body(UserProfile[].class);
            if (profiles == null || profiles.length != userIds.stream().distinct().count()) {
                throw new ContentPostException(ContentPostException.Reason.INVALID_MENTION);
            }
        } catch (ContentPostException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ContentPostException(ContentPostException.Reason.SERVICE_UNAVAILABLE);
        }
    }

    private record UserProfile(String id) {
    }
}
