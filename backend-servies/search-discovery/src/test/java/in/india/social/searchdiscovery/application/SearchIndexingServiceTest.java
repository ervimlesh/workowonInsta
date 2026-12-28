package in.india.social.searchdiscovery.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.anyMap;
import static org.mockito.Mockito.anyString;
import static org.mockito.ArgumentMatchers.argThat;

import in.india.social.searchdiscovery.infrastructure.persistence.repository.OpenSearchRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SearchIndexingServiceTest {
    private final OpenSearchRepository repository = mock(OpenSearchRepository.class);
    private final SearchIndexingService service = new SearchIndexingService(repository, 1);
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void indexesOnlyPublicSearchableProfileFieldsAndRequiresExplicitLocalityConsent() throws Exception {
        service.profileUpdated(mapper.readTree("""
                {"userId":"user-1","handle":"alice","displayName":"Alice","bio":"hello",
                 "visibility":"PUBLIC","searchable":true,"email":"private@example.test",
                 "localityCode":"IN-DEL"}
                """));

        verify(repository).index(eq("people"), eq("user-1"), argThat(document ->
                document.get("handle").equals("alice")
                        && !document.containsKey("email")
                        && !document.containsKey("localityCode")));
    }

    @Test
    void removesPrivateProfilesInsteadOfIndexingThem() throws Exception {
        service.profileUpdated(mapper.readTree("""
                {"userId":"user-2","handle":"hidden","visibility":"PRIVATE","searchable":true}
                """));

        verify(repository).delete("people", "user-2");
        verify(repository, never()).index(anyString(), anyString(), anyMap());
    }
}
