package in.india.social.contentpost.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import in.india.social.contentpost.domain.CommentsPolicy;
import in.india.social.contentpost.domain.PostVisibility;

import java.util.List;

public record PostWriteRequest(
        @NotBlank @Size(max = 5000) String caption,
        PostVisibility visibility,
        CommentsPolicy commentsPolicy,
        @Size(max = 30) @Pattern(regexp = "^[A-Za-z0-9_-]*$") String locationCode,
        @Size(max = 10) List<@Valid PostMediaRequest> media,
        @Size(max = 100) List<@Valid PostMentionRequest> mentions) {
}
