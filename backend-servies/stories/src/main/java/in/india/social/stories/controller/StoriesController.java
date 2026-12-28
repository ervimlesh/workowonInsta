package in.india.social.stories.controller;

import in.india.social.stories.application.StoriesService;
import in.india.social.stories.dto.CloseFriendsRequest;
import in.india.social.stories.dto.CreateStoryRequest;
import in.india.social.stories.dto.StoryResponse;
import in.india.social.stories.dto.StoryViewerResponse;
import in.india.social.stories.security.CallerIdentity;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/stories")
public class StoriesController {
    private final StoriesService stories;
    private final CallerIdentity identity;

    public StoriesController(StoriesService stories, CallerIdentity identity) {
        this.stories = stories;
        this.identity = identity;
    }

    @GetMapping("/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "stories",
                "status", "ACTIVE",
                "audiences", "PUBLIC,FOLLOWERS,CLOSE_FRIENDS,CUSTOM",
                "mediaReadiness", "READY/CLEAN/PUBLISHED");
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StoryResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateStoryRequest request) {
        return stories.create(identity.userId(jwt), identity.bearer(jwt), request);
    }

    @GetMapping("/{storyId}")
    public StoryResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID storyId) {
        return stories.get(storyId, identity.userId(jwt), identity.bearer(jwt));
    }

    @GetMapping("/users/{ownerId}")
    public List<StoryResponse> byOwner(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID ownerId) {
        return stories.byOwner(ownerId, identity.userId(jwt), identity.bearer(jwt));
    }

    @GetMapping("/feed")
    public List<StoryResponse> feed(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam List<UUID> owners) {
        return stories.feed(owners, identity.userId(jwt), identity.bearer(jwt));
    }

    @PostMapping("/{storyId}/views")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void view(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID storyId) {
        stories.recordView(storyId, identity.userId(jwt), identity.bearer(jwt));
    }

    @GetMapping("/{storyId}/viewers")
    public List<StoryViewerResponse> viewers(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID storyId) {
        return stories.viewers(storyId, identity.userId(jwt));
    }

    @DeleteMapping("/{storyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID storyId) {
        stories.delete(storyId, identity.userId(jwt));
    }

    @GetMapping("/me/close-friends")
    public List<UUID> closeFriends(@AuthenticationPrincipal Jwt jwt) {
        return stories.closeFriends(identity.userId(jwt));
    }

    @PutMapping("/me/close-friends")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replaceCloseFriends(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CloseFriendsRequest request) {
        stories.replaceCloseFriends(identity.userId(jwt), request);
    }
}
