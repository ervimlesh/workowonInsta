package in.india.social.mediaprocessing.domain;

import java.nio.file.Path;

public record ProcessedVariant(
        String variantCode,
        Path localPath,
        String s3Key,
        String mimeType,
        Integer width,
        Integer height,
        Integer bitrateKbps,
        Long durationMs,
        long sizeBytes) {
}
