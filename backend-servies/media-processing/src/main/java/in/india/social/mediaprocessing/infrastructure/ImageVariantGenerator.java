package in.india.social.mediaprocessing.infrastructure;

import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessedArtifact;
import in.india.social.mediaprocessing.domain.ProcessingException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ImageVariantGenerator {
    private final long maximumPixels;

    public ImageVariantGenerator(
            @Value("${app.processing.max-image-pixels:40000000}") long maximumPixels) {
        if (maximumPixels < 1) {
            throw new IllegalArgumentException("Maximum image pixels must be positive.");
        }
        this.maximumPixels = maximumPixels;
    }

    public ImageResult generate(Path source, Path workingDirectory, String mediaId) {
        BufferedImage image = decode(source);
        List<ProcessedVariant> variants = new ArrayList<>(2);
        List<ProcessedArtifact> artifacts = new ArrayList<>(2);
        addVariant(variants, image, workingDirectory.resolve("thumbnail-320.jpg"),
                artifacts, mediaId, "THUMBNAIL_320", 320, true);
        addVariant(variants, image, workingDirectory.resolve("feed-1080.jpg"),
                artifacts, mediaId, "FEED_1080", 1080, false);
        return new ImageResult(
                List.copyOf(variants),
                List.copyOf(artifacts),
                Map.of(
                        "sourceWidth", image.getWidth(),
                        "sourceHeight", image.getHeight(),
                        "derivativeCount", variants.size(),
                        "format", "jpeg"));
    }

    private BufferedImage decode(Path source) {
        try (ImageInputStream input = ImageIO.createImageInputStream(source.toFile())) {
            if (input == null) {
                throw invalidImage();
            }
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw invalidImage();
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > maximumPixels) {
                    throw new ProcessingException("IMAGE_DIMENSIONS", "Image dimensions exceed processing limits.", true);
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw invalidImage();
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ProcessingException("INVALID_IMAGE", "Image content could not be decoded.", true, exception);
        }
    }

    private void addVariant(
            List<ProcessedVariant> variants,
            BufferedImage source,
            Path destination,
            List<ProcessedArtifact> artifacts,
            String mediaId,
            String variantCode,
            int maxDimension,
            boolean crop) {
        BufferedImage rendered = crop
                ? centerCrop(source, maxDimension)
                : fit(source, maxDimension);
        try {
            if (!ImageIO.write(rendered, "jpeg", destination.toFile())) {
                throw new ProcessingException("IMAGE_ENCODER_UNAVAILABLE", "JPEG encoder is unavailable.", false);
            }
            long sizeBytes = Files.size(destination);
            String objectKey = "media/" + mediaId + "/variants/" + variantCode.toLowerCase(Locale.ROOT) + ".jpg";
            variants.add(new ProcessedVariant(
                    variantCode,
                    destination,
                    objectKey,
                    "image/jpeg",
                    rendered.getWidth(),
                    rendered.getHeight(),
                    null,
                    null,
                    sizeBytes));
            artifacts.add(new ProcessedArtifact(destination, objectKey, "image/jpeg", variantCode, sizeBytes));
        } catch (IOException exception) {
            throw new ProcessingException("IMAGE_VARIANT_WRITE_FAILED", "Could not create image rendition.", false, exception);
        }
    }

    private BufferedImage centerCrop(BufferedImage source, int size) {
        double scale = Math.max((double) size / source.getWidth(), (double) size / source.getHeight());
        int cropWidth = Math.min(source.getWidth(), (int) Math.ceil(size / scale));
        int cropHeight = Math.min(source.getHeight(), (int) Math.ceil(size / scale));
        int x = (source.getWidth() - cropWidth) / 2;
        int y = (source.getHeight() - cropHeight) / 2;
        return draw(source, size, size, x, y, cropWidth, cropHeight);
    }

    private BufferedImage fit(BufferedImage source, int maxDimension) {
        double scale = Math.min(1.0, (double) maxDimension / Math.max(source.getWidth(), source.getHeight()));
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));
        return draw(source, width, height, 0, 0, source.getWidth(), source.getHeight());
    }

    private BufferedImage draw(
            BufferedImage source,
            int width,
            int height,
            int sourceX,
            int sourceY,
            int sourceWidth,
            int sourceHeight) {
        BufferedImage target = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.drawImage(
                    source, 0, 0, width, height,
                    sourceX, sourceY, sourceX + sourceWidth, sourceY + sourceHeight, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private ProcessingException invalidImage() {
        return new ProcessingException("INVALID_IMAGE", "Object is not a supported image.", true);
    }

    public record ImageResult(
            List<ProcessedVariant> variants,
            List<ProcessedArtifact> artifacts,
            Map<String, Object> metadata) {
    }
}
