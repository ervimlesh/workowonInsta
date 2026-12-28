package in.india.social.stories.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

public record CloseFriendsRequest(@NotNull @Size(max = 500) List<@NotNull UUID> memberIds) {
}
