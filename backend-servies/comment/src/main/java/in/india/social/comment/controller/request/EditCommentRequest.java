package in.india.social.comment.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EditCommentRequest(@NotBlank @Size(max = 5000) String body) {
}
