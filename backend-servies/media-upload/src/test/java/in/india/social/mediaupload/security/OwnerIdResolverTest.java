package in.india.social.mediaupload.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class OwnerIdResolverTest {
    private final OwnerIdResolver resolver = new OwnerIdResolver();

    @Test
    void preservesUuidIdentityAndDeterministicallyMapsExistingIdentityIds() {
        UUID uuid = UUID.randomUUID();

        assertEquals(uuid, resolver.resolve(uuid.toString()));
        assertEquals(resolver.resolve("507f1f77bcf86cd799439011"),
                resolver.resolve("507f1f77bcf86cd799439011"));
        assertNotEquals(resolver.resolve("507f1f77bcf86cd799439011"),
                resolver.resolve("507f1f77bcf86cd799439012"));
    }
}
