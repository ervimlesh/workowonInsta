package in.india.social.mediaprocessing.application;

import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessedArtifact;
import in.india.social.mediaprocessing.domain.ProcessingException;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.domain.ProcessingResult;
import in.india.social.mediaprocessing.infrastructure.ClamAvScanner;
import in.india.social.mediaprocessing.infrastructure.ImageVariantGenerator;
import in.india.social.mediaprocessing.infrastructure.S3ProcessingStorage;
import in.india.social.mediaprocessing.infrastructure.VideoVariantGenerator;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;

@Service
public class MediaProcessingEngine {
    private static final Logger LOGGER = LoggerFactory.getLogger(MediaProcessingEngine.class);
    private final S3ProcessingStorage storage;
    private final ClamAvScanner scanner;
    private final ImageVariantGenerator imageGenerator;
    private final VideoVariantGenerator videoGenerator;
    private final String sourceBucket;
    private final String renditionBucket;
    private final Path temporaryRoot;

    public MediaProcessingEngine(
            S3ProcessingStorage storage,
            ClamAvScanner scanner,
            ImageVariantGenerator imageGenerator,
            VideoVariantGenerator videoGenerator,
            @Value("${app.s3.source-bucket:}") String sourceBucket,
            @Value("${app.s3.rendition-bucket:}") String renditionBucket,
            @Value("${app.processing.temp-dir:/tmp/media-processing}") String temporaryDirectory) {
        if (sourceBucket.isBlank() || renditionBucket.isBlank()) {
            throw new IllegalArgumentException("MEDIA_S3_BUCKET and MEDIA_RENDITION_BUCKET must be configured.");
        }
        this.storage = storage;
        this.scanner = scanner;
        this.imageGenerator = imageGenerator;
        this.videoGenerator = videoGenerator;
        this.sourceBucket = sourceBucket;
        this.renditionBucket = renditionBucket;
        this.temporaryRoot = Path.of(temporaryDirectory).toAbsolutePath().normalize();
    }

    public ProcessingResult process(ProcessingJob job) {
        if (!sourceBucket.equals(job.sourceBucket())) {
            throw new ProcessingException("INVALID_SOURCE_BUCKET", "Upload event references an unauthorized source bucket.", true);
        }
        Path workingDirectory;
        try {
            Files.createDirectories(temporaryRoot);
            workingDirectory = Files.createTempDirectory(temporaryRoot, "job-");
        } catch (IOException exception) {
            throw new ProcessingException("TEMP_STORAGE_UNAVAILABLE", "Processing workspace is unavailable.", false, exception);
        }

        List<ProcessedVariant> uploaded = new ArrayList<>();
        List<ProcessedArtifact> uploadedArtifacts = new ArrayList<>();
        try {
            Path sourceFile = workingDirectory.resolve("source.upload");
            downloadAndVerify(job, sourceFile);
            scanner.scan(sourceFile);

            List<ProcessedVariant> generated;
            List<ProcessedArtifact> artifacts;
            Map<String, Object> metadata;
            if ("IMAGE".equals(job.jobType())) {
                ImageVariantGenerator.ImageResult result =
                        imageGenerator.generate(sourceFile, workingDirectory, job.mediaId().toString());
                generated = result.variants();
                artifacts = result.artifacts();
                metadata = result.metadata();
            } else if ("VIDEO".equals(job.jobType())) {
                VideoVariantGenerator.VideoResult result =
                        videoGenerator.generate(sourceFile, workingDirectory, job.mediaId().toString());
                generated = result.variants();
                artifacts = result.artifacts();
                metadata = result.metadata();
            } else {
                throw new ProcessingException("UNSUPPORTED_JOB_TYPE", "Processing job type is not supported.", true);
            }

            for (ProcessedArtifact artifact : artifacts) {
                storage.putArtifact(renditionBucket, job.mediaId(), artifact);
                uploadedArtifacts.add(artifact);
            }
            uploaded.addAll(generated);
            return new ProcessingResult(List.copyOf(uploaded), List.copyOf(uploadedArtifacts), metadata);
        } catch (RuntimeException exception) {
            deleteUploadedArtifacts(uploadedArtifacts, exception);
            throw exception;
        } finally {
            deleteWorkspace(workingDirectory);
        }
    }

    public void discard(ProcessingResult result, ProcessingJob job) {
        RuntimeException cleanupFailure = null;
        for (ProcessedArtifact artifact : result.artifacts()) {
            try {
                storage.deleteVariant(renditionBucket, artifact.s3Key());
            } catch (RuntimeException exception) {
                if (cleanupFailure == null) {
                    cleanupFailure = exception;
                } else {
                    cleanupFailure.addSuppressed(exception);
                }
            }
        }
        if (cleanupFailure != null) {
            LOGGER.error("Could not remove renditions after persistence failed for media {}", job.mediaId(), cleanupFailure);
            throw cleanupFailure;
        }
    }

    private void downloadAndVerify(ProcessingJob job, Path destination) {
        storage.verifySourceMetadata(job);
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
        long total = 0;
        try (InputStream input = storage.openSource(job);
             var output = Files.newOutputStream(destination)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > job.sourceSizeBytes()) {
                    throw new ProcessingException("SOURCE_SIZE_MISMATCH", "Source object exceeds its declared size.", true);
                }
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
        } catch (ProcessingException exception) {
            throw exception;
        } catch (IOException | SdkException exception) {
            throw new ProcessingException("SOURCE_DOWNLOAD_FAILED", "Could not download the source media.", false, exception);
        }
        String checksum = HexFormat.of().formatHex(digest.digest());
        if (total != job.sourceSizeBytes() || !checksum.equalsIgnoreCase(job.checksumSha256())) {
            throw new ProcessingException("SOURCE_INTEGRITY_FAILED", "Source size or checksum does not match the upload event.", true);
        }
    }

    private void deleteUploadedArtifacts(List<ProcessedArtifact> uploaded, RuntimeException failure) {
        for (ProcessedArtifact artifact : uploaded) {
            try {
                storage.deleteVariant(renditionBucket, artifact.s3Key());
            } catch (RuntimeException cleanupFailure) {
                failure.addSuppressed(cleanupFailure);
            }
        }
    }

    private void deleteWorkspace(Path workingDirectory) {
        try (Stream<Path> paths = Files.walk(workingDirectory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException exception) {
            LOGGER.error("Could not remove media processing workspace {}", workingDirectory, exception);
        }
    }
}
