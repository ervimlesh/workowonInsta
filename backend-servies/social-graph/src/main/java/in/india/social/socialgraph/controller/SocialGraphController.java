package in.india.social.socialgraph.controller;

import java.util.List;
import java.util.Map;

import in.india.social.socialgraph.business.SocialGraphBusiness;
import in.india.social.socialgraph.dto.GraphDtos.Connection;
import in.india.social.socialgraph.dto.GraphDtos.Relationship;
import in.india.social.socialgraph.dto.GraphDtos.Suggestion;
import in.india.social.socialgraph.dto.GraphDtos.Summary;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/social-graph")
public class SocialGraphController {
    private final SocialGraphBusiness socialGraphBusiness;

    public SocialGraphController(SocialGraphBusiness socialGraphBusiness) {
        this.socialGraphBusiness = socialGraphBusiness;
    }

    @GetMapping("/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "social-graph",
                "status", "ACTIVE",
                "responsibility", "Follow relationships, requests, blocks, and follower actions.");
    }

    @GetMapping("/me/summary")
    public Summary summary(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.summary(currentUserId(jwt));
    }

    @GetMapping("/me/followers")
    public List<Connection> followers(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.followers(currentUserId(jwt));
    }

    @GetMapping("/me/following")
    public List<Connection> following(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.following(currentUserId(jwt));
    }

    @GetMapping("/me/requests")
    public List<Connection> incomingRequests(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.incomingRequests(currentUserId(jwt));
    }

    @GetMapping("/me/outgoing-requests")
    public List<Connection> outgoingRequests(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.outgoingRequests(currentUserId(jwt));
    }

    @GetMapping("/me/blocked")
    public List<Connection> blockedUsers(@AuthenticationPrincipal Jwt jwt) {
        return socialGraphBusiness.blockedUsers(currentUserId(jwt));
    }

    @GetMapping("/me/suggestions")
    public List<Suggestion> suggestions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam List<String> candidateIds) {
        return socialGraphBusiness.suggestions(currentUserId(jwt), candidateIds);
    }

    @GetMapping("/users/{userId}/summary")
    public Summary userSummary(@PathVariable String userId) {
        return socialGraphBusiness.summary(userId);
    }

    @GetMapping("/users/{userId}/followers")
    public List<Connection> userFollowers(@PathVariable String userId) {
        return socialGraphBusiness.followers(userId);
    }

    @GetMapping("/users/{userId}/following")
    public List<Connection> userFollowing(@PathVariable String userId) {
        return socialGraphBusiness.following(userId);
    }

    @GetMapping("/users/{targetUserId}/relationship")
    public Relationship relationship(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        return socialGraphBusiness.relationship(currentUserId(jwt), targetUserId);
    }

    @PostMapping("/users/{targetUserId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void follow(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.follow(currentUserId(jwt), targetUserId);
    }

    @DeleteMapping("/users/{targetUserId}/follow")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unfollow(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.unfollow(currentUserId(jwt), targetUserId);
    }

    @PostMapping("/users/{targetUserId}/requests")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestFollow(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.requestFollow(currentUserId(jwt), targetUserId);
    }

    @PostMapping("/requests/{requesterUserId}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acceptRequest(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String requesterUserId) {
        socialGraphBusiness.acceptRequest(currentUserId(jwt), requesterUserId);
    }

    @PostMapping("/requests/{requesterUserId}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void rejectRequest(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String requesterUserId) {
        socialGraphBusiness.rejectRequest(currentUserId(jwt), requesterUserId);
    }

    @DeleteMapping("/requests/{targetUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelRequest(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.cancelRequest(currentUserId(jwt), targetUserId);
    }

    @DeleteMapping("/followers/{followerUserId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFollower(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String followerUserId) {
        socialGraphBusiness.removeFollower(currentUserId(jwt), followerUserId);
    }

    @PostMapping("/users/{targetUserId}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void block(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.block(currentUserId(jwt), targetUserId);
    }

    @DeleteMapping("/users/{targetUserId}/block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unblock(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.unblock(currentUserId(jwt), targetUserId);
    }

    @PostMapping("/users/{targetUserId}/follow-back")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void followBack(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String targetUserId) {
        socialGraphBusiness.followBack(currentUserId(jwt), targetUserId);
    }

    private String currentUserId(Jwt jwt) {
        return jwt.getClaimAsString("userId");
    }
}
