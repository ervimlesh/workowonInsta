package in.india.social.searchdiscovery.infrastructure.opensearch;

import in.india.social.searchdiscovery.domain.SearchException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

@Component
public class OpenSearchIndexManager {
    private static final Pattern VERSIONED_INDEX = Pattern.compile("^([a-z-]+)-v(\\d+)$");
    private final OpenSearchRestClient client;
    private final int initialVersion;

    public OpenSearchIndexManager(
            OpenSearchRestClient client,
            @Value("${app.opensearch.index-version:1}") int initialVersion) {
        this.client = client;
        this.initialVersion = Math.max(1, initialVersion);
    }

    public void initialize() {
        installTemplates();
        for (String alias : List.of("people", "posts", "topics", "communities")) {
            ensureAlias(alias);
        }
    }

    public IndexVersion rebuild(String alias) {
        requireAlias(alias);
        JsonNode aliases = client.get("/_alias/" + alias);
        String oldIndex = firstField(aliases);
        Matcher matcher = VERSIONED_INDEX.matcher(oldIndex);
        if (!matcher.matches() || !matcher.group(1).equals(alias)) {
            throw new SearchException(HttpStatus.CONFLICT, "Current search index is not versioned as expected.");
        }
        int newVersion = Integer.parseInt(matcher.group(2)) + 1;
        String newIndex = alias + "-v" + newVersion;
        client.putEmpty("/" + newIndex);
        JsonNode result = client.post("/_reindex?refresh=true", Map.of(
                "source", Map.of("index", oldIndex),
                "dest", Map.of("index", newIndex)));
        if (result.path("timed_out").asBoolean(false)
                || result.path("failures").isArray() && !result.path("failures").isEmpty()
                || result.path("version_conflicts").asLong(0) > 0) {
            throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE,
                    "OpenSearch reindex did not complete successfully; the active alias was not changed.");
        }
        client.post("/_aliases", Map.of("actions", List.of(
                Map.of("remove", Map.of("index", oldIndex, "alias", alias)),
                Map.of("add", Map.of("index", newIndex, "alias", alias)))));
        return new IndexVersion(alias, oldIndex, newIndex, newVersion);
    }

    public List<IndexVersion> currentVersions() {
        return List.of("people", "posts", "topics", "communities").stream()
                .map(alias -> {
                    JsonNode aliases = client.get("/_alias/" + alias);
                    String index = firstField(aliases);
                    Matcher matcher = VERSIONED_INDEX.matcher(index);
                    return new IndexVersion(
                            alias, index, index, matcher.matches() ? Integer.parseInt(matcher.group(2)) : 0);
                })
                .toList();
    }

    private void ensureAlias(String alias) {
        if (client.getOrNull("/_alias/" + alias) != null) {
            return;
        }
        String index = alias + "-v" + initialVersion;
        try {
            client.putEmpty("/" + index);
        } catch (SearchException exception) {
            if (client.getOrNull("/" + index) == null) {
                throw exception;
            }
        }
        client.putEmpty("/" + index + "/_alias/" + alias);
    }

    private void installTemplates() {
        client.put("/_index_template/people-v-template", template("people-v*", Map.of(
                "userId", field("keyword"),
                "handle", field("search_as_you_type"),
                "displayName", field("search_as_you_type"),
                "bio", field("text"),
                "language", field("keyword"),
                "localityCode", field("keyword"),
                "followerCount", field("long"),
                "isPublic", field("boolean"),
                "searchable", field("boolean"),
                "indexVersion", field("integer"))));
        client.put("/_index_template/posts-v-template", template("posts-v*", Map.of(
                "postId", field("keyword"),
                "authorId", field("keyword"),
                "caption", field("text"),
                "hashtags", field("text"),
                "language", field("keyword"),
                "publishedAt", field("date"),
                "visibility", field("keyword"),
                "safetyState", field("keyword"),
                "indexVersion", field("integer"))));
        client.put("/_index_template/topics-v-template", template("topics-v*", Map.of(
                "topicId", field("keyword"),
                "name", field("search_as_you_type"),
                "language", field("keyword"),
                "regionCode", field("keyword"),
                "indexVersion", field("integer"))));
        client.put("/_index_template/communities-v-template", template("communities-v*", Map.of(
                "communityId", field("keyword"),
                "name", field("search_as_you_type"),
                "description", field("text"),
                "language", field("keyword"),
                "public", field("boolean"),
                "indexVersion", field("integer"))));
    }

    private Map<String, Object> template(String pattern, Map<String, Object> properties) {
        Map<String, Object> mappings = Map.of("properties", properties);
        return Map.of(
                "index_patterns", List.of(pattern),
                "template", Map.of(
                        "settings", Map.of("number_of_shards", 1, "number_of_replicas", 1),
                        "mappings", mappings));
    }

    private Map<String, Object> field(String type) {
        return Map.of("type", type);
    }

    private String firstField(JsonNode node) {
        var fields = node.propertyNames().iterator();
        if (!fields.hasNext()) {
            throw new SearchException(HttpStatus.SERVICE_UNAVAILABLE, "OpenSearch alias has no backing index.");
        }
        return fields.next();
    }

    private void requireAlias(String alias) {
        if (!List.of("people", "posts", "topics", "communities").contains(alias)) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "Search index alias is invalid.");
        }
    }

    public record IndexVersion(String alias, String currentIndex, String backingIndex, int version) {
    }
}
