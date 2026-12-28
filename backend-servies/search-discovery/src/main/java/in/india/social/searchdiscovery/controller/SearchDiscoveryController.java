package in.india.social.searchdiscovery.controller;

import in.india.social.searchdiscovery.application.SearchService;
import in.india.social.searchdiscovery.controller.response.CreatorSearchResponse;
import in.india.social.searchdiscovery.controller.response.PersonSearchResponse;
import in.india.social.searchdiscovery.controller.response.PostSearchResponse;
import in.india.social.searchdiscovery.controller.response.SearchPageResponse;
import in.india.social.searchdiscovery.controller.response.SearchSuggestionResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1")
public class SearchDiscoveryController {
    private final SearchService service;

    public SearchDiscoveryController(SearchService service) {
        this.service = service;
    }

    @GetMapping("/search/people")
    public SearchPageResponse<PersonSearchResponse> people(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @Size(min = 2, max = 256) String q,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String localityCode,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.people(q, language, localityCode, page, limit, jwt);
    }

    @GetMapping("/search/posts")
    public SearchPageResponse<PostSearchResponse> posts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @Size(min = 2, max = 256) String q,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String localityCode,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.posts(q, language, localityCode, page, limit, jwt);
    }

    @GetMapping("/search/suggest")
    public List<SearchSuggestionResponse> suggest(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam @Size(min = 1, max = 256) String q,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int limit) {
        return service.suggest(q, limit, jwt);
    }

    @GetMapping("/discovery/creators")
    public SearchPageResponse<CreatorSearchResponse> creators(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String localityCode,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.creators(language, localityCode, page, limit, jwt);
    }

    @GetMapping({"/search-discovery/capabilities", "/search/capabilities"})
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "search-discovery",
                "status", "ACTIVE",
                "responsibility", "Safety-filtered OpenSearch indexing, fuzzy search, autocomplete and creator discovery.");
    }
}
