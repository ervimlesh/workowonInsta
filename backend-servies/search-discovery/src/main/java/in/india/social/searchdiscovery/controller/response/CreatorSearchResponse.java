package in.india.social.searchdiscovery.controller.response;

public record CreatorSearchResponse(
        String userId,
        String handle,
        String displayName,
        long followerCount) {
}
