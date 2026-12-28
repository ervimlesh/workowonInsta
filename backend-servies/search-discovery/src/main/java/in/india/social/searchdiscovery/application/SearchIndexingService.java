package in.india.social.searchdiscovery.application;

import in.india.social.searchdiscovery.infrastructure.persistence.repository.OpenSearchRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class SearchIndexingService {
    private final OpenSearchRepository repository;
    private final int indexVersion;

    public SearchIndexingService(
            OpenSearchRepository repository,
            @Value("${app.opensearch.index-version:1}") int indexVersion) {
        this.repository = repository;
        this.indexVersion = Math.max(1, indexVersion);
    }

    public void profileUpdated(JsonNode payload) {
        String userId = firstText(payload, "userId", "id");
        if (userId == null) {
            throw new IllegalArgumentException("Profile event must include userId.");
        }
        if (!publicAndSearchable(payload)) {
            repository.delete("people", userId);
            return;
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("userId", userId);
        put(document, "handle", firstText(payload, "handle", "username"));
        put(document, "displayName", firstText(payload, "displayName", "name"));
        put(document, "bio", text(payload, "bio"));
        put(document, "language", text(payload, "language"));
        if (payload.path("coarseLocalityOptIn").asBoolean(false)) {
            String locality = text(payload, "localityCode");
            if (locality != null && locality.matches("[A-Za-z0-9_-]{2,16}")) {
                document.put("localityCode", locality.toUpperCase(Locale.ROOT));
            }
        }
        document.put("followerCount", Math.max(0, payload.path("followerCount").asLong(0)));
        document.put("isPublic", true);
        document.put("searchable", true);
        document.put("indexVersion", indexVersion);
        repository.index("people", userId, document);
    }

    public void postPublished(JsonNode payload) {
        String postId = firstText(payload, "postId", "id");
        if (postId == null) {
            throw new IllegalArgumentException("Post event must include postId.");
        }
        String status = text(payload, "status");
        String visibility = text(payload, "visibility");
        String safetyState = firstText(payload, "safetyState", "moderationStatus");
        if (!"PUBLISHED".equalsIgnoreCase(status)
                || !"PUBLIC".equalsIgnoreCase(visibility)
                || safetyState != null && !isApproved(safetyState)) {
            repository.delete("posts", postId);
            return;
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("postId", postId);
        put(document, "authorId", text(payload, "authorId"));
        put(document, "caption", text(payload, "caption"));
        document.put("hashtags", strings(payload.path("hashtags")));
        put(document, "language", text(payload, "language"));
        put(document, "publishedAt", text(payload, "publishedAt"));
        document.put("visibility", "PUBLIC");
        document.put("safetyState", "APPROVED");
        document.put("indexVersion", indexVersion);
        repository.index("posts", postId, document);
    }

    public void postDeleted(JsonNode payload) {
        String postId = firstText(payload, "postId", "id");
        if (postId == null) {
            throw new IllegalArgumentException("Post deletion event must include postId.");
        }
        repository.delete("posts", postId);
    }

    public void privacyChanged(JsonNode payload) {
        String userId = firstText(payload, "userId", "id");
        if (userId == null) {
            throw new IllegalArgumentException("Privacy event must include userId.");
        }
        boolean privateAccount = payload.path("privateAccount").asBoolean(
                "PRIVATE".equalsIgnoreCase(text(payload, "visibility")));
        if (privateAccount) {
            repository.delete("people", userId);
            repository.deletePostsByAuthor(userId);
        } else {
            profileUpdated(payload);
        }
    }

    public void userBlocked(JsonNode payload) {
        requiredText(payload, "blockerId");
        requiredText(payload, "blockedId");
    }

    public void hashtagResolved(JsonNode payload) {
        String id = firstText(payload, "topicId", "id", "hashtag");
        String name = firstText(payload, "name", "hashtag", "topicKey");
        if (id == null || name == null) {
            throw new IllegalArgumentException("Hashtag event must include an ID and name.");
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("topicId", id);
        document.put("name", name);
        put(document, "language", text(payload, "language"));
        put(document, "regionCode", text(payload, "regionCode"));
        document.put("indexVersion", indexVersion);
        repository.index("topics", id, document);
    }

    public void communityUpdated(JsonNode payload) {
        String id = firstText(payload, "communityId", "id");
        if (id == null) {
            throw new IllegalArgumentException("Community event must include communityId.");
        }
        boolean isPublic = payload.path("public").asBoolean(
                "PUBLIC".equalsIgnoreCase(text(payload, "visibility")));
        if (!isPublic) {
            repository.delete("communities", id);
            return;
        }
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("communityId", id);
        put(document, "name", text(payload, "name"));
        put(document, "description", text(payload, "description"));
        put(document, "language", text(payload, "language"));
        document.put("public", true);
        document.put("indexVersion", indexVersion);
        repository.index("communities", id, document);
    }

    public void communityDeleted(JsonNode payload) {
        String id = firstText(payload, "communityId", "id");
        if (id == null) {
            throw new IllegalArgumentException("Community deletion event must include communityId.");
        }
        repository.delete("communities", id);
    }

    private boolean publicAndSearchable(JsonNode payload) {
        String visibility = text(payload, "visibility");
        boolean privateAccount = payload.path("privateAccount").asBoolean(false);
        boolean publicProfile = "PUBLIC".equalsIgnoreCase(visibility)
                || payload.path("isPublic").asBoolean(false)
                || payload.path("public").asBoolean(false)
                || payload.has("privateAccount") && !privateAccount;
        boolean searchable = !payload.has("searchable") || payload.path("searchable").asBoolean(false);
        String status = text(payload, "status");
        return publicProfile && searchable && (status == null || "ACTIVE".equalsIgnoreCase(status));
    }

    private boolean isApproved(String value) {
        return "APPROVED".equalsIgnoreCase(value) || "SAFE".equalsIgnoreCase(value);
    }

    private List<String> strings(JsonNode node) {
        if (!node.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode value : node) {
            String text = value.asString(null);
            if (text != null && !text.isBlank() && values.size() < 100) {
                values.add(text.strip().toLowerCase(Locale.ROOT));
            }
        }
        return List.copyOf(values);
    }

    private String firstText(JsonNode node, String... fields) {
        for (String field : fields) {
            String value = text(node, field);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private String text(JsonNode node, String field) {
        String value = node.path(field).asString(null);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private String requiredText(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null) {
            throw new IllegalArgumentException("Event field '" + field + "' is required.");
        }
        return value;
    }

    private void put(Map<String, Object> map, String key, String value) {
        if (value != null) {
            map.put(key, value);
        }
    }
}
