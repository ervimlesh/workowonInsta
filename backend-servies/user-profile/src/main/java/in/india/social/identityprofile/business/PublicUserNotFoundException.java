package in.india.social.identityprofile.business;

public class PublicUserNotFoundException extends RuntimeException {
    public PublicUserNotFoundException() {
        super("The requested active profile was not found.");
    }
}
