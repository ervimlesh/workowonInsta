package in.india.social.comment.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReportCommentRequest(
        @NotBlank @Size(max = 40) String reason,
        @Size(max = 1000) String details) {
}
