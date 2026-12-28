package in.india.social.likereaction.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SetReactionRequest(
        @NotBlank @Size(max = 24) String reactionType) {
}
