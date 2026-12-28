package in.india.social.searchdiscovery.infrastructure.opensearch;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.searchdiscovery.domain.SearchException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class OpenSearchIndexManagerTest {
    @Test
    void doesNotSwapAliasWhenReindexTimesOut() throws Exception {
        OpenSearchRestClient client = mock(OpenSearchRestClient.class);
        JsonMapper mapper = JsonMapper.builder().build();
        when(client.get("/_alias/posts")).thenReturn(mapper.readTree("""
                {"posts-v1":{"aliases":{"posts":{}}}}
                """));
        when(client.post(eq("/_reindex?refresh=true"), any())).thenReturn(mapper.readTree("""
                {"timed_out":true,"failures":[],"version_conflicts":0}
                """));
        OpenSearchIndexManager manager = new OpenSearchIndexManager(client, 1);

        assertThrows(SearchException.class, () -> manager.rebuild("posts"));

        verify(client, never()).post(eq("/_aliases"), any());
    }

    @Test
    void doesNotSwapAliasWhenReindexReportsFailures() throws Exception {
        OpenSearchRestClient client = mock(OpenSearchRestClient.class);
        JsonMapper mapper = JsonMapper.builder().build();
        when(client.get("/_alias/posts")).thenReturn(mapper.readTree("""
                {"posts-v1":{"aliases":{"posts":{}}}}
                """));
        when(client.post(eq("/_reindex?refresh=true"), any())).thenReturn(mapper.readTree("""
                {"timed_out":false,"failures":[{"cause":{"type":"mapper_parsing_exception"}}]}
                """));
        OpenSearchIndexManager manager = new OpenSearchIndexManager(client, 1);

        assertThrows(SearchException.class, () -> manager.rebuild("posts"));

        verify(client, never()).post(eq("/_aliases"), any());
    }
}
