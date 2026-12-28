package in.india.social.searchdiscovery.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.searchdiscovery.infrastructure.opensearch.OpenSearchRestClient;
import in.india.social.searchdiscovery.infrastructure.persistence.repository.OpenSearchRepository;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenSearchRepositoryTest {
    @Test
    void buildsStructuredFuzzySearchWithSafetyAndBlockFilters() throws Exception {
        OpenSearchRestClient client = mock(OpenSearchRestClient.class);
        OpenSearchRepository repository = new OpenSearchRepository(client);
        JsonNode emptyResponse = JsonMapper.builder().build().readTree("""
                {"hits":{"total":{"value":0},"hits":[]}}
                """);
        when(client.post(anyString(), any())).thenReturn(emptyResponse);

        repository.searchPosts("cats", "en", null, List.of("blocked-user"), 0, 20);

        ArgumentCaptor<Object> request = ArgumentCaptor.forClass(Object.class);
        verify(client).post(eq("/posts/_search"), request.capture());
        Map<?, ?> body = (Map<?, ?>) request.getValue();
        Map<?, ?> query = (Map<?, ?>) body.get("query");
        Map<?, ?> functionScore = (Map<?, ?>) query.get("function_score");
        Map<?, ?> bool = (Map<?, ?>) ((Map<?, ?>) functionScore.get("query")).get("bool");
        List<?> mustNot = (List<?>) bool.get("must_not");
        assertEquals(Map.of("terms", Map.of("authorId", List.of("blocked-user"))), mustNot.getFirst());
        assertEquals(2, ((List<?>) bool.get("filter")).size());
    }

    @Test
    void excludesCallerAndBlockedUsersFromAutocompleteCandidates() throws Exception {
        OpenSearchRestClient client = mock(OpenSearchRestClient.class);
        OpenSearchRepository repository = new OpenSearchRepository(client);
        JsonNode emptyResponse = JsonMapper.builder().build().readTree("""
                {"hits":{"total":{"value":0},"hits":[]}}
                """);
        when(client.post(anyString(), any())).thenReturn(emptyResponse);

        repository.suggestPeople("cat", 10, "viewer", List.of("blocked"));

        ArgumentCaptor<Object> request = ArgumentCaptor.forClass(Object.class);
        verify(client).post(eq("/people/_search"), request.capture());
        Map<?, ?> body = (Map<?, ?>) request.getValue();
        Map<?, ?> query = (Map<?, ?>) body.get("query");
        Map<?, ?> bool = (Map<?, ?>) query.get("bool");
        assertEquals(List.of(
                Map.of("term", Map.of("userId", "viewer")),
                Map.of("terms", Map.of("userId", List.of("blocked")))), bool.get("must_not"));
    }
}
