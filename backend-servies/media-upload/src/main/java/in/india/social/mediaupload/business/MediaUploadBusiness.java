package in.india.social.mediaupload.business;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import in.india.social.mediaupload.dto.MediaUploadResponse;
import in.india.social.mediaupload.repository.MediaUploadRepository;
import in.india.social.mediaupload.repository.MediaUploadRepository.Asset;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MediaUploadBusiness {
    private static final long MAX_BYTES = 10 * 1024 * 1024;
    private static final long MAX_PIXELS = 40_000_000L;
    private final MediaUploadRepository repository;
    private final Path storageRoot;

    public MediaUploadBusiness(
            MediaUploadRepository repository,
            @Value("${app.media.storage-dir}") String storageDirectory) {
        this.repository = repository;
        this.storageRoot = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    public MediaUploadResponse upload(String ownerId, MultipartFile file) {
        if (ownerId == null || ownerId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user ID is missing.");
        }
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an image to upload.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Images must be 10 MB or smaller.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The uploaded image could not be read.", exception);
        }
        ImageInfo image = inspectImage(bytes);
        UUID mediaId = UUID.randomUUID();
        String extension = switch (image.format()) {
            case "jpeg", "jpg" -> "jpg";
            case "png" -> "png";
            case "gif" -> "gif";
            default -> throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported image format.");
        };
        String objectKey = mediaId + "." + extension;
        Path storedFile = storageRoot.resolve(objectKey).normalize();
        if (!storedFile.startsWith(storageRoot)) {
            throw new IllegalStateException("Generated media path escaped the storage directory.");
        }

        try {
            Files.createDirectories(storageRoot);
            Files.write(storedFile, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Image storage is unavailable.", exception);
        }
        try {
            repository.insert(new Asset(mediaId, ownerId, objectKey, image.contentType(), bytes.length, "READY"));
        } catch (DataAccessException exception) {
            try {
                Files.deleteIfExists(storedFile);
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw exception;
        }
        return new MediaUploadResponse(
                mediaId.toString(),
                "READY",
                image.contentType(),
                bytes.length,
                "/api/v1/media-upload/" + mediaId + "/content");
    }

    public Readiness readiness(String ownerId, String mediaId) {
        Asset asset = ownedAsset(ownerId, mediaId);
        return new Readiness(asset.id().toString(), asset.status());
    }

    public StoredImage content(String ownerId, String mediaId) {
        Asset asset = ownedAsset(ownerId, mediaId);
        Path imagePath = storageRoot.resolve(asset.objectKey()).normalize();
        if (!imagePath.startsWith(storageRoot)) {
            throw new IllegalStateException("Stored media path escaped the storage directory.");
        }
        try {
            return new StoredImage(Files.readAllBytes(imagePath), asset.mimeType());
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Stored image is unavailable.", exception);
        }
    }

    private Asset ownedAsset(String ownerId, String mediaId) {
        final UUID id;
        try {
            id = UUID.fromString(mediaId);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found.");
        }
        return repository.findById(id.toString())
                .filter(asset -> asset.ownerId().equals(ownerId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Image not found."));
    }

    private ImageInfo inspectImage(byte[] bytes) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (input == null) {
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File is not a supported image.");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File is not a supported image.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || (long) width * height > MAX_PIXELS) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image dimensions are not supported.");
                }
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                String contentType = switch (format) {
                    case "jpeg", "jpg" -> "image/jpeg";
                    case "png" -> "image/png";
                    case "gif" -> "image/gif";
                    default -> throw new ResponseStatusException(
                            HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only JPEG, PNG, and GIF images are supported.");
                };
                return new ImageInfo(format, contentType);
            } finally {
                reader.dispose();
            }
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "File is not a supported image.", exception);
        }
    }

    private record ImageInfo(String format, String contentType) {
    }

    public record Readiness(String mediaId, String status) {
    }

    public record StoredImage(byte[] bytes, String contentType) {
    }
}
