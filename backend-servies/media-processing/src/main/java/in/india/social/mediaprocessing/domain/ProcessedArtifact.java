package in.india.social.mediaprocessing.domain;

import java.nio.file.Path;

public record ProcessedArtifact(Path localPath, String s3Key, String mimeType, String artifactCode, long sizeBytes) {
}
