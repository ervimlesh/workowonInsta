package in.india.social.likereaction.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ReactionTypeTest {
    @Test
    void parsesCaseInsensitivelyAndRejectsUnknownTypes() {
        assertEquals(ReactionType.LOVE, ReactionType.parse(" love "));

        ReactionException exception = assertThrows(
                ReactionException.class, () -> ReactionType.parse("CLAP"));
        assertEquals(HttpStatus.BAD_REQUEST, exception.status());
    }
}
