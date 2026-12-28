package in.india.social.comment.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ModerateCommentRequest(
        @NotBlank @Pattern(regexp = "VISIBLE|HIDDEN|REMOVED") String status,
        @Size(max = 500) String reason) {
}
