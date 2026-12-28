package in.india.social.identityprofile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateDisplayNameRequest(@NotBlank @Size(max = 50) String displayName) {
}
