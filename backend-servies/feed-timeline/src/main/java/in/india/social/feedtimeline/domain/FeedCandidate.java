package in.india.social.feedtimeline.domain;

import java.time.Instant;
import java.util.UUID;

public record FeedCandidate(UUID postId, UUID authorId, Instant publishedAt, double score) {
}
