package in.india.social.mediaprocessing.infrastructure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ImageVariantGeneratorTest {
    @TempDir
    Path tempDirectory;

    @Test
    void createsSquareThumbnailAndBoundedFeedJpeg() throws Exception {
        Path input = tempDirectory.resolve("source.png");
        ImageIO.write(new BufferedImage(800, 400, BufferedImage.TYPE_INT_ARGB), "png", input.toFile());
        ImageVariantGenerator generator = new ImageVariantGenerator(40_000_000);

        var result = generator.generate(input, tempDirectory, "media-id");

        assertEquals(2, result.variants().size());
        assertEquals(800, result.metadata().get("sourceWidth"));
        assertEquals(400, result.metadata().get("sourceHeight"));
        assertEquals(320, result.variants().getFirst().width());
        assertEquals(320, result.variants().getFirst().height());
        assertEquals("image/jpeg", result.variants().getFirst().mimeType());
        assertTrue(Files.size(result.variants().getFirst().localPath()) > 0);
        assertEquals(800, result.variants().get(1).width());
        assertEquals(400, result.variants().get(1).height());
    }
}
