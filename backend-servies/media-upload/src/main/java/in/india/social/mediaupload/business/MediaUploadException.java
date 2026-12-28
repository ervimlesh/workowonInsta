package in.india.social.mediaupload.business;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class MediaUploadException extends ResponseStatusException {
    private final boolean integrityFailure;

    private MediaUploadException(HttpStatus status, String message, Throwable cause, boolean integrityFailure) {
        super(status, message, cause);
        this.integrityFailure = integrityFailure;
    }

    public static MediaUploadException invalidMultipartRequest(String message) {
        return new MediaUploadException(HttpStatus.BAD_REQUEST, message, null, false);
    }

    public static MediaUploadException objectNotFound() {
        return new MediaUploadException(HttpStatus.CONFLICT, "Uploaded S3 object was not found.", null, false);
    }

    public static MediaUploadException integrityFailure(String message) {
        return new MediaUploadException(HttpStatus.UNPROCESSABLE_ENTITY, message, null, true);
    }

    public static MediaUploadException storageFailure(String message, Throwable cause) {
        return new MediaUploadException(HttpStatus.BAD_GATEWAY, message, cause, false);
    }

    public boolean isIntegrityFailure() {
        return integrityFailure;
    }
}
