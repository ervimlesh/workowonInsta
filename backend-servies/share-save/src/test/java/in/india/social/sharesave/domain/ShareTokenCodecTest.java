package in.india.social.sharesave.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShareTokenCodecTest {
    private final ShareTokenCodec codec = new ShareTokenCodec();

    @Test
    void createsUrlSafeRandomTokensAndStoresOnlyStableSha256Hashes() {
        String first = codec.generate();
        String second = codec.generate();

        assertNotEquals(first, second);
        assertTrue(first.matches("[A-Za-z0-9_-]{43}"));
        assertEquals(64, codec.hash(first).length());
        assertNotEquals(first, codec.hash(first));
        assertEquals(codec.hash(first), codec.hash(first));
    }
}
