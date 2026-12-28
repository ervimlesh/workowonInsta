package in.india.social.contentpost.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PostMediaRequest(
        @NotBlank @Pattern(regexp = "^[a-fA-F0-9-]{36}$") String mediaId,
        @Min(0) int sortOrder,
        @Size(max = 500) String altText) {
}
