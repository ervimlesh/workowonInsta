package in.india.social.mediaupload.dto;

public record MediaUploadResponse(
        String mediaId,
        String status,
        String contentType,
        long sizeBytes,
        String contentUrl) {
}
