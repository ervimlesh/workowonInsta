package in.india.social.likereaction.domain;

import java.util.Locale;

public enum ReactionType {
    LIKE,
    LOVE,
    HAHA,
    WOW,
    SAD,
    ANGRY;

    public static ReactionType parse(String value) {
        try {
            return ReactionType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ReactionException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "reactionType must be one of LIKE, LOVE, HAHA, WOW, SAD, ANGRY.",
                    exception);
        }
    }

    public boolean isLike() {
        return this == LIKE;
    }
}
