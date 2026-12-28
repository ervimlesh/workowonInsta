package in.india.social.searchdiscovery.application;

import in.india.social.searchdiscovery.controller.response.CreatorSearchResponse;
import in.india.social.searchdiscovery.controller.response.PersonSearchResponse;
import in.india.social.searchdiscovery.controller.response.PostSearchResponse;
import in.india.social.searchdiscovery.controller.response.PostSearchResponse.MediaItem;
import in.india.social.searchdiscovery.controller.response.SearchPageResponse;
import in.india.social.searchdiscovery.controller.response.SearchSuggestionResponse;
import in.india.social.searchdiscovery.domain.SearchException;
import in.india.social.searchdiscovery.domain.SearchQueryValidator;
import in.india.social.searchdiscovery.infrastructure.client.ContentPostClient;
import in.india.social.searchdiscovery.infrastructure.client.ContentPostClient.PostView;
import in.india.social.searchdiscovery.infrastructure.client.IdentityProfileClient;
import in.india.social.searchdiscovery.infrastructure.client.IdentityProfileClient.PublicProfile;
import in.india.social.searchdiscovery.infrastructure.client.SocialGraphClient;
import in.india.social.searchdiscovery.infrastructure.opensearch.OpenSearchIndexManager;
import in.india.social.searchdiscovery.infrastructure.opensearch.OpenSearchIndexManager.IndexVersion;
import in.india.social.searchdiscovery.infrastructure.persistence.repository.OpenSearchRepository;
import in.india.social.searchdiscovery.infrastructure.persistence.repository.OpenSearchRepository.SearchResults;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class SearchService {
    private final OpenSearchRepository repository;
    private final SearchQueryValidator validator;
    private final IdentityProfileClient identityClient;
    private final ContentPostClient contentClient;
    private final SocialGraphClient socialGraphClient;
    private final OpenSearchIndexManager indexManager;
    private final int maximumPageSize;

    public SearchService(
            OpenSearchRepository repository,
            SearchQueryValidator validator,
            IdentityProfileClient identityClient,
            ContentPostClient contentClient,
            SocialGraphClient socialGraphClient,
            OpenSearchIndexManager indexManager,
            @Value("${app.search.max-page-size:50}") int maximumPageSize) {
        this.repository = repository;
        this.validator = validator;
        this.identityClient = identityClient;
        this.contentClient = contentClient;
        this.socialGraphClient = socialGraphClient;
        this.indexManager = indexManager;
        this.maximumPageSize = Math.max(1, Math.min(maximumPageSize, 50));
    }

    public SearchPageResponse<PersonSearchResponse> people(
            String query,
            String language,
            String localityCode,
            int page,
            int limit,
            Jwt jwt) {
        String normalizedQuery = validator.requireQuery(query, 2);
        validatePage(page, limit);
        String normalizedLanguage = validator.optionalLanguage(language);
        String locality = validator.optionalLocality(localityCode, optedIn(jwt));
        String viewerId = jwt.getClaimAsString("userId");
        Set<String> blocked = socialGraphClient.blockedUserIds(jwt.getTokenValue());
        SearchResults hits = repository.searchPeople(
                normalizedQuery, normalizedLanguage, locality, viewerId, List.copyOf(blocked), page, limit);
        List<String> candidates = hitIds(hits.documents(), "userId", "id");
        Set<String> visibleIds = socialGraphClient.visibleUsers(candidates, jwt.getTokenValue());
        Map<String, PublicProfile> profiles = new LinkedHashMap<>();
        for (PublicProfile profile : identityClient.publicProfiles(
                candidates.stream().filter(visibleIds::contains).toList(), jwt.getTokenValue())) {
            profiles.put(profile.id(), profile);
        }
        List<PersonSearchResponse> results = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "userId", "id");
            PublicProfile profile = profiles.get(id);
            if (profile != null) {
                results.add(new PersonSearchResponse(profile.id(), profile.handle(), profile.displayName()));
            }
        }
        return new SearchPageResponse<>(results, page, limit, results.size());
    }

    public SearchPageResponse<PostSearchResponse> posts(
            String query,
            String language,
            String localityCode,
            int page,
            int limit,
            Jwt jwt) {
        String normalizedQuery = validator.requireQuery(query, 2);
        validatePage(page, limit);
        String normalizedLanguage = validator.optionalLanguage(language);
        String locality = validator.optionalLocality(localityCode, optedIn(jwt));
        Set<String> blocked = socialGraphClient.blockedUserIds(jwt.getTokenValue());
        SearchResults hits = repository.searchPosts(
                normalizedQuery, normalizedLanguage, locality, List.copyOf(blocked), page, limit);
        List<PostSearchResponse> results = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "postId", "id");
            if (id == null) {
                continue;
            }
            PostView post = contentClient.visiblePublishedPublicPost(id, jwt.getTokenValue());
            if (post != null) {
                results.add(new PostSearchResponse(
                        post.id(),
                        post.authorId(),
                        post.caption(),
                        post.visibility(),
                        post.publishedAt(),
                        post.hashtags(),
                        post.media() == null ? List.of() : post.media().stream()
                                .map(media -> new MediaItem(media.mediaId(), media.sortOrder(), media.altText()))
                                .toList()));
            }
        }
        return new SearchPageResponse<>(results, page, limit, results.size());
    }

    public SearchPageResponse<CreatorSearchResponse> creators(
            String language,
            String localityCode,
            int page,
            int limit,
            Jwt jwt) {
        validatePage(page, limit);
        String normalizedLanguage = validator.optionalLanguage(language);
        String locality = validator.optionalLocality(localityCode, optedIn(jwt));
        String viewerId = jwt.getClaimAsString("userId");
        Set<String> blocked = socialGraphClient.blockedUserIds(jwt.getTokenValue());
        SearchResults hits = repository.discoverCreators(
                normalizedLanguage, locality, viewerId, List.copyOf(blocked), page, limit);
        List<String> candidates = hitIds(hits.documents(), "userId", "id");
        Set<String> visibleIds = socialGraphClient.visibleUsers(candidates, jwt.getTokenValue());
        Map<String, PublicProfile> profiles = new LinkedHashMap<>();
        for (PublicProfile profile : identityClient.publicProfiles(
                candidates.stream().filter(visibleIds::contains).toList(), jwt.getTokenValue())) {
            profiles.put(profile.id(), profile);
        }
        List<CreatorSearchResponse> results = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "userId", "id");
            PublicProfile profile = profiles.get(id);
            if (profile != null) {
                results.add(new CreatorSearchResponse(
                        profile.id(), profile.handle(), profile.displayName(), hit.path("followerCount").asLong(0)));
            }
        }
        return new SearchPageResponse<>(results, page, limit, results.size());
    }

    public List<SearchSuggestionResponse> suggest(String query, int limit, Jwt jwt) {
        String normalizedQuery = validator.requireQuery(query, 1);
        validatePage(0, limit);
        List<String> blockedUserIds = List.copyOf(socialGraphClient.blockedUserIds(jwt.getTokenValue()));
        String viewerId = jwt.getClaimAsString("userId");
        List<List<SearchSuggestionResponse>> categories = List.of(
                peopleSuggestions(repository.suggestPeople(normalizedQuery, limit, viewerId, blockedUserIds), jwt),
                postSuggestions(repository.suggestPosts(normalizedQuery, limit, blockedUserIds), jwt),
                directSuggestions("topic", repository.suggestTopics(normalizedQuery, limit)),
                directSuggestions("community", repository.suggestCommunities(normalizedQuery, limit)));
        List<SearchSuggestionResponse> suggestions = new ArrayList<>(limit);
        for (int index = 0; suggestions.size() < limit; index++) {
            boolean added = false;
            for (List<SearchSuggestionResponse> category : categories) {
                if (index < category.size()) {
                    suggestions.add(category.get(index));
                    added = true;
                    if (suggestions.size() == limit) {
                        break;
                    }
                }
            }
            if (!added) {
                break;
            }
        }
        return List.copyOf(suggestions);
    }

    public List<IndexVersion> indices() {
        return indexManager.currentVersions();
    }

    public IndexVersion rebuild(String alias) {
        return indexManager.rebuild(alias);
    }

    private List<SearchSuggestionResponse> peopleSuggestions(
            SearchResults hits,
            Jwt jwt) {
        List<String> candidates = hitIds(hits.documents(), "userId", "id");
        Set<String> visible = socialGraphClient.visibleUsers(candidates, jwt.getTokenValue());
        Map<String, PublicProfile> profiles = new LinkedHashMap<>();
        for (PublicProfile profile : identityClient.publicProfiles(
                candidates.stream().filter(visible::contains).toList(), jwt.getTokenValue())) {
            profiles.put(profile.id(), profile);
        }
        List<SearchSuggestionResponse> output = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "userId", "id");
            PublicProfile profile = profiles.get(id);
            if (profile != null) {
                output.add(new SearchSuggestionResponse("person", profile.id(), profile.displayName(), profile.handle()));
            }
        }
        return List.copyOf(output);
    }

    private List<SearchSuggestionResponse> postSuggestions(
            SearchResults hits,
            Jwt jwt) {
        List<SearchSuggestionResponse> output = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "postId", "id");
            if (id == null) {
                continue;
            }
            PostView post = contentClient.visiblePublishedPublicPost(id, jwt.getTokenValue());
            if (post != null) {
                output.add(new SearchSuggestionResponse(
                        "post", post.id(), post.caption(), post.authorId()));
            }
        }
        return List.copyOf(output);
    }

    private List<SearchSuggestionResponse> directSuggestions(
            String type,
            SearchResults hits) {
        List<SearchSuggestionResponse> output = new ArrayList<>();
        for (JsonNode hit : hits.documents()) {
            String id = firstText(hit, "topicId", "communityId", "id", "hashtag");
            String title = firstText(hit, "name", "hashtag", "caption");
            if (id != null && title != null) {
                output.add(new SearchSuggestionResponse(type, id, title, text(hit, "description")));
            }
        }
        return List.copyOf(output);
    }

    private void validatePage(int page, int limit) {
        if (limit > maximumPageSize) {
            throw new SearchException(HttpStatus.BAD_REQUEST, "limit exceeds " + maximumPageSize + ".");
        }
        validator.page(page, limit);
    }

    private boolean optedIn(Jwt jwt) {
        return Boolean.TRUE.equals(jwt.getClaimAsBoolean("coarseLocalityOptIn"));
    }

    private List<String> hitIds(List<JsonNode> hits, String primary, String fallback) {
        return hits.stream()
                .map(hit -> firstText(hit, primary, fallback))
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();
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
        return value == null || value.isBlank() ? null : value;
    }
}
