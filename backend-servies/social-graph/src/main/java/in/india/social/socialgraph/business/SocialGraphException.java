package in.india.social.socialgraph.business;

public class SocialGraphException extends RuntimeException {
    private final Reason reason;

    public SocialGraphException(Reason reason) {
        super(reason.message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public enum Reason {
        INVALID_USER_ID("User ID is invalid."),
        INVALID_SUGGESTION_REQUEST("At most 100 valid candidate IDs may be requested."),
        SELF_RELATIONSHIP("You cannot create a relationship with yourself."),
        BLOCKED("This relationship is blocked."),
        REQUEST_NOT_FOUND("The pending follow request was not found.");

        private final String message;

        Reason(String message) {
            this.message = message;
        }
    }
}
