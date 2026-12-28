package in.india.social.mediaupload.dto;

import java.time.Instant;

public record UploadPartResponse(int partNumber, String uploadMethod, long contentLength, String uploadUrl, Instant expiresAt) {
}
