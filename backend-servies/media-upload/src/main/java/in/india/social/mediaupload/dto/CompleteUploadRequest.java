package in.india.social.mediaupload.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

public record CompleteUploadRequest(
        @NotEmpty @Size(max = 10_000) List<@NotNull @Valid Part> parts) {
    public record Part(
            @Min(1) @Max(10_000) int partNumber,
            @NotBlank @Size(max = 1024) String eTag) {
    }
}
