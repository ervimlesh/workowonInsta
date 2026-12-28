package in.india.social.stories.dto;

import in.india.social.stories.domain.AudiencePolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CreateStoryRequest(
        @NotNull AudiencePolicy audiencePolicy,
        @NotEmpty @Size(max = 10) List<@Valid StoryItemRequest> items,
        @Size(max = 500) List<@NotNull UUID> audienceUserIds) {
    public record StoryItemRequest(@NotNull UUID mediaId, @Size(max = 500) String caption) {
    }
}
