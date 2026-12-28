package in.india.social.socialgraph.dto;

import java.time.Instant;

public final class GraphDtos {
    private GraphDtos() {
    }

    public record Summary(
            String userId,
            long followerCount,
            long followingCount,
            long incomingRequestCount,
            long outgoingRequestCount,
            long blockedCount) {
    }

    public record Connection(String userId, Instant since) {
    }

    public record Suggestion(String userId, long mutualFollowingCount) {
    }

    public record Relationship(
            String userId,
            boolean following,
            boolean followsYou,
            boolean outgoingRequestPending,
            boolean incomingRequestPending,
            boolean blockedByMe,
            boolean blockedYou) {
    }
}
