package in.india.social.mediaprocessing.domain;

public class ProcessingException extends RuntimeException {
    private final String errorCode;
    private final boolean permanent;

    public ProcessingException(String errorCode, String message, boolean permanent) {
        super(message);
        this.errorCode = errorCode;
        this.permanent = permanent;
    }

    public ProcessingException(String errorCode, String message, boolean permanent, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
        this.permanent = permanent;
    }

    public String errorCode() {
        return errorCode;
    }

    public boolean permanent() {
        return permanent;
    }
}
