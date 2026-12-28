package in.india.social.comment.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CommentCursorCodecTest {
    private final CommentCursorCodec codec = new CommentCursorCodec();

    @Test
    void generatedCursorIsValidAndMalformedCursorIsRejected() {
        assertDoesNotThrow(() -> codec.validate(codec.newToken()));
        assertThrows(CommentException.class, () -> codec.validate("not-a-valid-cursor"));
    }
}
