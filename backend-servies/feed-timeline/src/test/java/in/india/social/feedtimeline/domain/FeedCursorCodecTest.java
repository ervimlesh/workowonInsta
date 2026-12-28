package in.india.social.feedtimeline.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class FeedCursorCodecTest {
    private final FeedCursorCodec codec = new FeedCursorCodec();

    @Test
    void cursorIsRandomOpaqueAndRejectsModifiedTokens() {
        String token = codec.newToken();

        assertEquals(43, token.length());
        codec.validate(token);
        assertThrows(FeedException.class, () -> codec.validate(token + "x"));
        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(FeedException.class, () -> codec.validate("not-a-cursor")).status());
    }
}
