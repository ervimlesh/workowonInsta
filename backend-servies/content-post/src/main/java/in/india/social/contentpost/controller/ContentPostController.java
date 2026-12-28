package in.india.social.contentpost.controller;

import java.util.List;
import java.util.Map;

import in.india.social.contentpost.business.ContentPostBusiness;
import in.india.social.contentpost.dto.PostResponse;
import in.india.social.contentpost.dto.PostWriteRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ContentPostController {
    private final ContentPostBusiness contentPostBusiness;

    public ContentPostController(ContentPostBusiness contentPostBusiness) {
        this.contentPostBusiness = contentPostBusiness;
    }

    @GetMapping({"/capabilities", "/content-post/capabilities"})
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "content-post",
                "status", "ACTIVE",
                "responsibility", "Post drafts, publication lifecycle, visibility and author-owned edits.");
    }

    @PostMapping("/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse createDraft(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PostWriteRequest request) {
        return contentPostBusiness.createDraft(currentUserId(jwt), request, jwt.getTokenValue());
    }

    @PatchMapping("/posts/{postId}")
    public PostResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId,
            @Valid @RequestBody PostWriteRequest request) {
        return contentPostBusiness.update(currentUserId(jwt), postId, request, jwt.getTokenValue());
    }

    @PostMapping("/posts/{postId}/publish")
    public PostResponse publish(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId) {
        return contentPostBusiness.publish(currentUserId(jwt), postId, jwt.getTokenValue());
    }

    @DeleteMapping("/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId) {
        contentPostBusiness.delete(currentUserId(jwt), postId);
    }

    @GetMapping("/posts/{postId}")
    public PostResponse postById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId) {
        return contentPostBusiness.postById(postId, currentUserId(jwt), jwt.getTokenValue());
    }

    @GetMapping({"/me/posts", "/content-post/me/posts"})
    public List<PostResponse> myPosts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "50") int limit) {
        String userId = currentUserId(jwt);
        return contentPostBusiness.postsByAuthor(userId, userId, jwt.getTokenValue(), limit);
    }

    @GetMapping("/me/drafts")
    public List<PostResponse> myDrafts(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "50") int limit) {
        return contentPostBusiness.ownDrafts(currentUserId(jwt), limit);
    }

    @GetMapping({"/users/{userId}/posts", "/content-post/users/{userId}/posts"})
    public List<PostResponse> userPosts(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String userId,
            @RequestParam(defaultValue = "50") int limit) {
        return contentPostBusiness.postsByAuthor(userId, currentUserId(jwt), jwt.getTokenValue(), limit);
    }

    @PostMapping("/content-post/me/posts")
    @ResponseStatus(HttpStatus.CREATED)
    public PostResponse createAndPublishLegacy(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PostWriteRequest request) {
        return contentPostBusiness.createAndPublish(currentUserId(jwt), request, jwt.getTokenValue());
    }

    @PutMapping("/content-post/posts/{postId}")
    public PostResponse updateLegacy(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId,
            @Valid @RequestBody PostWriteRequest request) {
        return contentPostBusiness.update(currentUserId(jwt), postId, request, jwt.getTokenValue());
    }

    @DeleteMapping("/content-post/posts/{postId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLegacy(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String postId) {
        contentPostBusiness.delete(currentUserId(jwt), postId);
    }

    private String currentUserId(Jwt jwt) {
        return jwt.getClaimAsString("userId");
    }
}
