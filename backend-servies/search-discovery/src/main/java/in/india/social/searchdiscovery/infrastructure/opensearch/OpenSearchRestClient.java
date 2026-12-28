package in.india.social.searchdiscovery.infrastructure.opensearch;

import in.india.social.searchdiscovery.domain.SearchException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

@Component
public class OpenSearchRestClient {
    private final RestClient restClient;

    public OpenSearchRestClient(
            RestClient.Builder builder,
            @Value("${app.opensearch.url}") String endpoint,
            @Value("${app.opensearch.username:}") String username,
            @Value("${app.opensearch.password:}") String password) {
        RestClient.Builder configured = builder.baseUrl(endpoint);
        if (!username.isBlank()) {
            configured.defaultHeaders(headers -> headers.setBasicAuth(username, password));
        }
        restClient = configured.build();
    }

    public JsonNode get(String path) {
        try {
            return restClient.get().uri(path).retrieve().body(JsonNode.class);
        } catch (HttpClientErrorException.NotFound exception) {
            throw new SearchException(HttpStatus.NOT_FOUND, "OpenSearch resource was not found.", exception);
        } catch (RestClientException exception) {
            throw unavailable(exception);
        }
    }

    public JsonNode getOrNull(String path) {
        try {
            return get(path);
        } catch (SearchException exception) {
            if (exception.status() == HttpStatus.NOT_FOUND) {
                return null;
            }
            throw exception;
        }
    }

    public JsonNode put(String path, Object body) {
        try {
            return restClient.put()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            throw unavailable(exception);
        }
    }

    public void putEmpty(String path) {
        try {
            restClient.put().uri(path).retrieve().toBodilessEntity();
        } catch (RestClientException exception) {
            throw unavailable(exception);
        }
    }

    public JsonNode post(String path, Object body) {
        try {
            return restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientException exception) {
            throw unavailable(exception);
        }
    }

    public JsonNode delete(String path) {
        try {
            return restClient.delete().uri(path).retrieve().body(JsonNode.class);
        } catch (HttpClientErrorException.NotFound exception) {
            throw new SearchException(HttpStatus.NOT_FOUND, "OpenSearch document was not found.", exception);
        } catch (RestClientException exception) {
            throw unavailable(exception);
        }
    }

    public URI documentUri(String alias, String id) {
        return URI.create("/" + alias + "/_doc/" + org.springframework.web.util.UriUtils.encodePathSegment(
                id, StandardCharsets.UTF_8));
    }

    private SearchException unavailable(RestClientException exception) {
        return new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "OpenSearch request failed.", exception);
    }
}
