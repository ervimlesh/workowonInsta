package in.india.social.identityprofile.business;

public class InactiveAccountException extends RuntimeException {
    public InactiveAccountException() {
        super("This account is not active.");
    }
}
