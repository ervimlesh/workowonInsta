package in.india.social.identityprofile.business;

import java.util.regex.Pattern;

import in.india.social.identityprofile.domain.UserProfile;

public final class ProfileNameResolver {
    private static final Pattern GENERATED_HANDLE = Pattern.compile("user-[a-f0-9]{12}", Pattern.CASE_INSENSITIVE);

    private ProfileNameResolver() {
    }

    public static String displayName(UserProfile user) {
        if (user.getDisplayName() != null && !user.getDisplayName().isBlank()) {
            return user.getDisplayName();
        }
        String handle = user.getHandle();
        return handle == null || GENERATED_HANDLE.matcher(handle).matches() ? null : handle;
    }

    public static String tokenDisplayName(UserProfile user) {
        String displayName = displayName(user);
        return displayName == null ? "Add your name" : displayName;
    }
}
