package in.india.social.mediaprocessing.infrastructure;

import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessedArtifact;
import in.india.social.mediaprocessing.domain.ProcessingException;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

@Component
public class S3ProcessingStorage {
    private final S3Client s3Client;

    public S3ProcessingStorage(S3Client s3Client) {
        this.s3Client = s3Client;
    }

    public void verifySourceMetadata(ProcessingJob job) {
        try {
            var head = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(job.sourceBucket())
                    .key(job.sourceKey())
                    .build());
            if (head.contentLength() == null || head.contentLength() != job.sourceSizeBytes()
                    || !job.mimeType().equalsIgnoreCase(head.contentType())) {
                throw new ProcessingException("SOURCE_METADATA_MISMATCH", "S3 source metadata does not match the upload event.", true);
            }
        } catch (ProcessingException exception) {
            throw exception;
        } catch (SdkException exception) {
            throw new ProcessingException("SOURCE_METADATA_UNAVAILABLE", "Could not verify source object metadata.", false, exception);
        }
    }

    public InputStream openSource(ProcessingJob job) {
        try {
            return s3Client.getObject(GetObjectRequest.builder()
                    .bucket(job.sourceBucket())
                    .key(job.sourceKey())
                    .build());
        } catch (SdkException exception) {
            throw new ProcessingException("SOURCE_DOWNLOAD_FAILED", "Could not open source media from S3.", false, exception);
        }
    }

    public void putArtifact(String bucket, UUID mediaId, ProcessedArtifact artifact) {
        try {
            s3Client.putObject(PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(artifact.s3Key())
                            .contentType(artifact.mimeType())
                            .metadata(Map.of(
                                    "media-id", mediaId.toString(),
                                    "artifact-code", artifact.artifactCode()))
                            .build(),
                    RequestBody.fromFile(artifact.localPath()));
        } catch (SdkException exception) {
            throw new ProcessingException("RENDITION_UPLOAD_FAILED", "Could not store generated rendition in S3.", false, exception);
        }
    }

    public void deleteVariant(String bucket, String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (SdkException exception) {
            throw new ProcessingException("RENDITION_DELETE_FAILED", "Could not clean up a generated S3 rendition.", false, exception);
        }
    }
}
