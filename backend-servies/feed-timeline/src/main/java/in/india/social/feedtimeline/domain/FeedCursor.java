package in.india.social.feedtimeline.domain;

import java.time.Instant;
import java.util.UUID;

public record FeedCursor(Instant publishedAt, UUID postId) {
}
