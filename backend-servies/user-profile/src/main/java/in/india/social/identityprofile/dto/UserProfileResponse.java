package in.india.social.identityprofile.dto;

import in.india.social.identityprofile.domain.UserRole;

public record UserProfileResponse(String id, String email, String displayName, String handle, UserRole role) {
}
