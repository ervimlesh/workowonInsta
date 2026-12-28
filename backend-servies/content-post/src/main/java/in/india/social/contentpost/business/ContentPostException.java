package in.india.social.contentpost.business;

public class ContentPostException extends RuntimeException {
    private final Reason reason;

    public ContentPostException(Reason reason) {
        super(reason.message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public enum Reason {
        INVALID_USER_ID("User ID is invalid."),
        INVALID_POST_ID("Post ID is invalid."),
        INVALID_CAPTION("Caption must contain between 1 and 5000 characters."),
        INVALID_METADATA("Post metadata is invalid."),
        INVALID_MENTION("A mentioned user or caption offset is invalid."),
        POST_NOT_FOUND("Post not found."),
        POST_NOT_PUBLISHABLE("This post cannot be published in its current state."),
        MEDIA_NOT_READY("All attached media must finish processing before publishing."),
        MODERATION_REJECTED("This post did not pass moderation."),
        SERVICE_UNAVAILABLE("A required platform service is unavailable.");

        private final String message;

        Reason(String message) {
            this.message = message;
        }
    }
}
