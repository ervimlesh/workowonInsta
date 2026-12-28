package in.india.social.stories.dto;

import java.time.Instant;
import java.util.UUID;

public record StoryViewerResponse(UUID viewerId, Instant viewedAt) {
}
