package in.india.social.searchdiscovery.infrastructure.client;

import in.india.social.searchdiscovery.domain.SearchException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class SocialGraphClient {
    private final RestClient client;

    public SocialGraphClient(
            RestClient.Builder builder,
            @Value("${app.services.social-graph-url}") String baseUrl) {
        client = builder.baseUrl(baseUrl).build();
    }

    public Set<String> blockedUserIds(String bearerToken) {
        try {
            Connection[] blocked = client.get()
                    .uri("/api/v1/social-graph/me/blocked")
                    .headers(headers -> headers.setBearerAuth(bearerToken))
                    .retrieve()
                    .body(Connection[].class);
            Set<String> ids = new HashSet<>();
            if (blocked != null) {
                for (Connection connection : blocked) {
                    ids.add(connection.userId());
                }
            }
            return Set.copyOf(ids);
        } catch (RestClientException exception) {
            throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "Block state could not be verified.", exception);
        }
    }

    public Set<String> visibleUsers(List<String> candidateIds, String bearerToken) {
        Set<String> blockedByMe = blockedUserIds(bearerToken);
        List<String> visible = new ArrayList<>();
        for (String candidateId : candidateIds.stream().distinct().toList()) {
            if (blockedByMe.contains(candidateId)) {
                continue;
            }
            try {
                Relationship relationship = client.get()
                        .uri("/api/v1/social-graph/users/{userId}/relationship", candidateId)
                        .headers(headers -> headers.setBearerAuth(bearerToken))
                        .retrieve()
                        .body(Relationship.class);
                if (relationship != null && !relationship.blockedByMe() && !relationship.blockedYou()) {
                    visible.add(candidateId);
                }
            } catch (RestClientException exception) {
                throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "Candidate visibility could not be verified.", exception);
            }
        }
        return Set.copyOf(visible);
    }

    private record Connection(String userId) {
    }

    private record Relationship(
            String userId,
            boolean following,
            boolean followsYou,
            boolean outgoingRequestPending,
            boolean incomingRequestPending,
            boolean blockedByMe,
            boolean blockedYou) {
    }
}
