package in.india.social.mediaupload.infrastructure;

import in.india.social.mediaupload.business.MediaUploadException;
import in.india.social.mediaupload.dto.CompleteUploadRequest;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.ChecksumMode;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.UploadPartPresignRequest;

@Component
public class S3MediaStorage {
    public static final Duration URL_TTL = Duration.ofMinutes(10);
    public static final int MULTIPART_PART_SIZE_BYTES = 16 * 1024 * 1024;

    private final S3Client s3Client;
    private final S3Presigner presigner;
    private final String bucket;

    public S3MediaStorage(
            S3Client s3Client,
            S3Presigner presigner,
            @Value("${app.s3.bucket:}") String bucket) {
        this.s3Client = s3Client;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    public String bucket() {
        if (bucket.isBlank()) {
            throw new IllegalStateException("MEDIA_S3_BUCKET must be configured for S3 uploads.");
        }
        return bucket;
    }

    public String createMultipart(String key, String mimeType, String checksumSha256, long expectedSize) {
        return s3Client.createMultipartUpload(CreateMultipartUploadRequest.builder()
                .bucket(bucket())
                .key(key)
                .contentType(mimeType)
                .metadata(Map.of(
                        "expected-size", Long.toString(expectedSize),
                        "expected-checksum-sha256", checksumSha256))
                .build()).uploadId();
    }

    public String presignPut(String key, String mimeType, String checksumSha256, long expectedSize) {
        var request = PutObjectRequest.builder()
                .bucket(bucket())
                .key(key)
                .contentType(mimeType)
                .contentLength(expectedSize)
                .checksumSHA256(toBase64Checksum(checksumSha256))
                .build();
        var presigned = presigner.presignPutObject(PutObjectPresignRequest.builder()
                .signatureDuration(URL_TTL)
                .putObjectRequest(request)
                .build());
        return presigned.url().toExternalForm();
    }

    public String presignPart(String key, String multipartId, int partNumber, long contentLength) {
        var request = UploadPartRequest.builder()
                .bucket(bucket())
                .key(key)
                .uploadId(multipartId)
                .partNumber(partNumber)
                .contentLength(contentLength)
                .build();
        return presigner.presignUploadPart(UploadPartPresignRequest.builder()
                .signatureDuration(URL_TTL)
                .uploadPartRequest(request)
                .build()).url().toExternalForm();
    }

    public void completeMultipart(String key, String multipartId, List<CompleteUploadRequest.Part> parts) {
        TreeSet<Integer> seen = new TreeSet<>();
        List<CompletedPart> completedParts = parts.stream()
                .sorted((left, right) -> Integer.compare(left.partNumber(), right.partNumber()))
                .map(part -> {
                    if (!seen.add(part.partNumber())) {
                        throw MediaUploadException.invalidMultipartRequest("Multipart part numbers must be unique.");
                    }
                    return CompletedPart.builder().partNumber(part.partNumber()).eTag(part.eTag()).build();
                })
                .toList();
        if (completedParts.isEmpty() || completedParts.get(0).partNumber() != 1) {
            throw MediaUploadException.invalidMultipartRequest("Multipart upload must include part 1.");
        }
        try {
            s3Client.completeMultipartUpload(CompleteMultipartUploadRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .uploadId(multipartId)
                    .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                    .build());
        } catch (S3Exception exception) {
            throw MediaUploadException.storageFailure("S3 could not complete the multipart upload.", exception);
        }
    }

    public VerifiedObject verify(String key, String mimeType, long expectedSize, String checksumSha256) {
        final HeadObjectResponse head;
        try {
            head = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .checksumMode(ChecksumMode.ENABLED)
                    .build());
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404) {
                throw MediaUploadException.objectNotFound();
            }
            throw MediaUploadException.storageFailure("Could not verify the uploaded S3 object.", exception);
        }
        if (head.contentLength() == null || head.contentLength() != expectedSize
                || !mimeType.equalsIgnoreCase(head.contentType())) {
            throw MediaUploadException.integrityFailure("Uploaded object size or content type does not match the session.");
        }

        String actualChecksum = checksumObject(key, mimeType);
        if (!actualChecksum.equalsIgnoreCase(checksumSha256)) {
            throw MediaUploadException.integrityFailure("Uploaded object checksum does not match the session.");
        }
        return new VerifiedObject(head.contentLength(), actualChecksum);
    }

    private String checksumObject(String key, String expectedMimeType) {
        try (ResponseInputStream<?> input = s3Client.getObject(GetObjectRequest.builder()
                .bucket(bucket())
                .key(key)
                .build())) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = new byte[64 * 1024];
            byte[] signature = new byte[16];
            int signatureLength = 0;
            int read;
            while ((read = input.read(bytes)) != -1) {
                if (signatureLength < signature.length) {
                    int copied = Math.min(read, signature.length - signatureLength);
                    System.arraycopy(bytes, 0, signature, signatureLength, copied);
                    signatureLength += copied;
                }
                digest.update(bytes, 0, read);
            }
            validateFileSignature(expectedMimeType, signature, signatureLength);
            return HexFormat.of().formatHex(digest.digest());
        } catch (S3Exception exception) {
            throw MediaUploadException.storageFailure("Could not read the uploaded object for checksum verification.", exception);
        } catch (IOException exception) {
            throw MediaUploadException.storageFailure("Could not read the uploaded object for checksum verification.", exception);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private void validateFileSignature(String mimeType, byte[] signature, int length) {
        boolean matches = switch (mimeType) {
            case "image/jpeg" -> length >= 3
                    && (signature[0] & 0xff) == 0xff
                    && (signature[1] & 0xff) == 0xd8
                    && (signature[2] & 0xff) == 0xff;
            case "image/png" -> length >= 8
                    && (signature[0] & 0xff) == 0x89
                    && signature[1] == 'P' && signature[2] == 'N' && signature[3] == 'G'
                    && (signature[4] & 0xff) == 0x0d && (signature[5] & 0xff) == 0x0a
                    && (signature[6] & 0xff) == 0x1a && (signature[7] & 0xff) == 0x0a;
            case "image/gif" -> length >= 6
                    && signature[0] == 'G' && signature[1] == 'I' && signature[2] == 'F'
                    && signature[3] == '8' && (signature[4] == '7' || signature[4] == '9')
                    && signature[5] == 'a';
            case "video/mp4" -> length >= 8
                    && signature[4] == 'f' && signature[5] == 't'
                    && signature[6] == 'y' && signature[7] == 'p';
            default -> false;
        };
        if (!matches) {
            throw MediaUploadException.integrityFailure("Uploaded object content does not match its declared media type.");
        }
    }

    public void abortMultipart(String key, String multipartId) {
        if (multipartId == null || multipartId.isBlank()) {
            return;
        }
        try {
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucket()).key(key).uploadId(multipartId).build());
        } catch (S3Exception exception) {
            if (exception.statusCode() == 404
                    || (exception.awsErrorDetails() != null
                            && "NoSuchUpload".equals(exception.awsErrorDetails().errorCode()))) {
                return;
            }
            throw MediaUploadException.storageFailure("Could not abort the S3 multipart upload.", exception);
        }
    }

    public void deleteObject(String key) {
        try {
            s3Client.deleteObject(DeleteObjectRequest.builder().bucket(bucket()).key(key).build());
        } catch (S3Exception exception) {
            throw MediaUploadException.storageFailure("Could not delete the abandoned S3 object.", exception);
        }
    }

    private String toBase64Checksum(String hexChecksum) {
        return Base64.getEncoder().encodeToString(HexFormat.of().parseHex(hexChecksum));
    }

    public String checksumHeaderValue(String hexChecksum) {
        return toBase64Checksum(hexChecksum);
    }

    public record VerifiedObject(long sizeBytes, String checksumSha256) {
    }
}
