package in.india.social.searchdiscovery.infrastructure.persistence.repository;

import in.india.social.searchdiscovery.domain.SearchException;
import in.india.social.searchdiscovery.infrastructure.opensearch.OpenSearchRestClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;

@Repository
public class OpenSearchRepository {
    private final OpenSearchRestClient client;

    public OpenSearchRepository(OpenSearchRestClient client) {
        this.client = client;
    }

    public void index(String alias, String id, Map<String, Object> document) {
        client.put(client.documentUri(alias, id) + "?refresh=false", document);
    }

    public void delete(String alias, String id) {
        try {
            client.delete("/" + alias + "/_doc/" + encode(id));
        } catch (SearchException exception) {
            if (exception.status() != HttpStatus.NOT_FOUND) {
                throw exception;
            }
        }
    }

    public void deletePostsByAuthor(String authorId) {
        client.post("/posts/_delete_by_query?refresh=true", Map.of(
                "query", Map.of("term", Map.of("authorId", authorId))));
    }

    public SearchResults searchPeople(
            String query,
            String language,
            String localityCode,
            String excludedUserId,
            List<String> blockedUserIds,
            int page,
            int limit) {
        List<Object> filters = new ArrayList<>(List.of(
                Map.of("term", Map.of("isPublic", true)),
                Map.of("term", Map.of("searchable", true))));
        return search("people", buildQuery(
                query, "handle^4", "displayName^3", "bio", language, localityCode,
                "userId", excludedUserId, blockedUserIds, filters), page, limit,
                List.of(Map.of("_score", "desc"), Map.of("followerCount", "desc")));
    }

    public SearchResults searchPosts(
            String query,
            String language,
            String localityCode,
            List<String> blockedAuthorIds,
            int page,
            int limit) {
        List<Object> filters = new ArrayList<>(List.of(
                Map.of("term", Map.of("visibility", "PUBLIC")),
                Map.of("term", Map.of("safetyState", "APPROVED"))));
        return search("posts", buildQuery(
                query, "caption^3", "hashtags^2", "caption",
                language, localityCode,
                "authorId", null, blockedAuthorIds, filters), page, limit,
                List.of(Map.of("_score", "desc"), Map.of("publishedAt", "desc")));
    }

    public SearchResults discoverCreators(
            String language,
            String localityCode,
            String excludedUserId,
            List<String> blockedUserIds,
            int page,
            int limit) {
        List<Object> filters = new ArrayList<>(List.of(
                Map.of("term", Map.of("isPublic", true)),
                Map.of("term", Map.of("searchable", true))));
        List<Object> mustNot = new ArrayList<>();
        if (excludedUserId != null) {
            mustNot.add(Map.of("term", Map.of("userId", excludedUserId)));
        }
        if (!blockedUserIds.isEmpty()) {
            mustNot.add(Map.of("terms", Map.of("userId", blockedUserIds)));
        }
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", List.of(Map.of("match_all", Map.of())));
        bool.put("filter", filters);
        if (!mustNot.isEmpty()) {
            bool.put("must_not", mustNot);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", withBoosts(Map.of("bool", bool), language, localityCode));
        body.put("from", page * limit);
        body.put("size", limit);
        body.put("sort", List.of(Map.of("followerCount", Map.of("order", "desc")), Map.of("_id", "asc")));
        return decode(client.post("/people/_search", body));
    }

    public SearchResults suggestPeople(
            String query, int limit, String excludedUserId, List<String> blockedUserIds) {
        return suggest("people", query, limit, "userId", excludedUserId, blockedUserIds);
    }

    public SearchResults suggestPosts(String query, int limit, List<String> blockedAuthorIds) {
        return suggest("posts", query, limit, "authorId", null, blockedAuthorIds);
    }

    public SearchResults suggestTopics(String query, int limit) {
        return suggest("topics", query, limit, null, null, List.of());
    }

    public SearchResults suggestCommunities(String query, int limit) {
        return suggest("communities", query, limit, null, null, List.of());
    }

    private SearchResults suggest(
            String alias,
            String query,
            int limit,
            String excludedField,
            String excludedId,
            List<String> excludedIds) {
        List<String> fields = switch (alias) {
            case "people" -> List.of("handle", "handle._2gram", "handle._3gram",
                    "displayName", "displayName._2gram", "displayName._3gram");
            case "posts" -> List.of("caption", "hashtags");
            case "topics", "communities" -> List.of("name", "name._2gram", "name._3gram", "description");
            default -> throw new SearchException(HttpStatus.BAD_REQUEST, "Search index alias is invalid.");
        };
        List<Object> filters = switch (alias) {
            case "people" -> List.of(
                    Map.of("term", Map.of("isPublic", true)),
                    Map.of("term", Map.of("searchable", true)));
            case "posts" -> List.of(
                    Map.of("term", Map.of("visibility", "PUBLIC")),
                    Map.of("term", Map.of("safetyState", "APPROVED")));
            case "communities" -> List.of(Map.of("term", Map.of("public", true)));
            default -> List.of();
        };
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", List.of(Map.of("multi_match", Map.of(
                "query", query, "type", "bool_prefix", "fields", fields))));
        bool.put("filter", filters);
        List<Object> mustNot = new ArrayList<>();
        if (excludedField != null && excludedId != null) {
            mustNot.add(Map.of("term", Map.of(excludedField, excludedId)));
        }
        if (excludedField != null && !excludedIds.isEmpty()) {
            mustNot.add(Map.of("terms", Map.of(excludedField, excludedIds)));
        }
        if (!mustNot.isEmpty()) {
            bool.put("must_not", mustNot);
        }
        Map<String, Object> body = Map.of(
                "query", Map.of("bool", bool),
                "size", limit,
                "sort", List.of(Map.of("_score", "desc")));
        return decode(client.post("/" + alias + "/_search", body));
    }

    private SearchResults search(
            String alias,
            Map<String, Object> query,
            int page,
            int limit,
            List<Object> sort) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("query", query);
        body.put("from", page * limit);
        body.put("size", limit);
        body.put("sort", sort);
        return decode(client.post("/" + alias + "/_search", body));
    }

    private Map<String, Object> buildQuery(
            String query,
            String fieldOne,
            String fieldTwo,
            String fieldThree,
            String language,
            String localityCode,
            String blockedField,
            String excludedId,
            List<String> blockedIds,
            List<Object> filters) {
        Map<String, Object> textMatch = Map.of(
                "multi_match", Map.of(
                        "query", query,
                        "fields", List.of(fieldOne, fieldTwo, fieldThree),
                        "fuzziness", "AUTO",
                        "operator", "and"));
        List<Object> mustNot = new ArrayList<>();
        if (excludedId != null) {
            mustNot.add(Map.of("term", Map.of(blockedField, excludedId)));
        }
        if (!blockedIds.isEmpty()) {
            mustNot.add(Map.of("terms", Map.of(blockedField, blockedIds)));
        }
        Map<String, Object> bool = new LinkedHashMap<>();
        bool.put("must", List.of(textMatch));
        bool.put("filter", filters);
        if (!mustNot.isEmpty()) {
            bool.put("must_not", mustNot);
        }
        return withBoosts(Map.of("bool", bool), language, localityCode);
    }

    private Map<String, Object> withBoosts(
            Map<String, Object> query,
            String language,
            String localityCode) {
        if (language == null && localityCode == null) {
            return query;
        }
        Map<String, Object> functionScore = new LinkedHashMap<>();
        functionScore.put("query", query);
        List<Object> functions = new ArrayList<>();
        if (language != null) {
            functions.add(Map.of("filter", Map.of("term", Map.of("language", language)),
                    "weight", 1.25));
        }
        if (localityCode != null) {
            functions.add(Map.of("filter", Map.of("term", Map.of("localityCode", localityCode)),
                    "weight", 1.1));
        }
        functionScore.put("functions", functions);
        functionScore.put("score_mode", "sum");
        functionScore.put("boost_mode", "sum");
        return Map.of("function_score", functionScore);
    }

    private SearchResults decode(JsonNode response) {
        JsonNode hits = response.path("hits").path("hits");
        List<JsonNode> documents = new ArrayList<>();
        for (JsonNode hit : hits) {
            documents.add(hit.path("_source"));
        }
        JsonNode total = response.path("hits").path("total");
        long totalHits = total.isObject() ? total.path("value").asLong(0) : total.asLong(0);
        return new SearchResults(List.copyOf(documents), totalHits);
    }

    private String encode(String id) {
        return org.springframework.web.util.UriUtils.encodePathSegment(id, java.nio.charset.StandardCharsets.UTF_8);
    }

    public record SearchResults(List<JsonNode> documents, long total) {
    }
}
