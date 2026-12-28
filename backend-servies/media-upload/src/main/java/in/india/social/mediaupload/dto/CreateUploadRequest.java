package in.india.social.mediaupload.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateUploadRequest(
        @NotBlank @Size(max = 150) String mimeType,
        @Positive long expectedSize,
        @NotBlank @Pattern(regexp = "(?i)^[a-f0-9]{64}$") String checksumSha256,
        @Pattern(regexp = "(?i)^(AUTO|SIMPLE|MULTIPART)$") String uploadMode) {
}
