package in.india.social.comment.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CommentRulesTest {
    private final CommentRules rules = new CommentRules(20, 1, 5);

    @Test
    void stripsBodyAndReturnsMentionOffsets() {
        CommentRules.ValidatedComment result = rules.validate("  hi @alice  ");

        assertEquals("hi @alice", result.body());
        assertEquals(new CommentRules.Mention("alice", 3, 9), result.mentions().getFirst());
    }

    @Test
    void rejectsExcessLinksAndOverlongBody() {
        CommentException linkException =
                assertThrows(CommentException.class, () -> rules.validate("https://one.test https://two.test"));
        CommentException lengthException =
                assertThrows(CommentException.class, () -> rules.validate("012345678901234567890"));

        assertEquals(HttpStatus.BAD_REQUEST, linkException.status());
        assertEquals(HttpStatus.BAD_REQUEST, lengthException.status());
    }
}
