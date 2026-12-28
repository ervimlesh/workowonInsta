package in.india.social.mediaupload.business;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import in.india.social.mediaupload.repository.MediaUploadRepository;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class MediaUploadBusinessTest {
    @Mock
    private MediaUploadRepository repository;

    @TempDir
    private Path tempDirectory;

    @Test
    void acceptsAndPersistsDecodedPngImage() throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", png);
        MediaUploadBusiness business = new MediaUploadBusiness(repository, tempDirectory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", png.toByteArray());

        var response = business.upload("507f1f77bcf86cd799439011", file);

        assertEquals("READY", response.status());
        assertEquals("image/png", response.contentType());
        try (var storedFiles = Files.list(tempDirectory)) {
            assertEquals(1, storedFiles.count());
        }
        verify(repository).insert(any(MediaUploadRepository.Asset.class));
    }

    @Test
    void rejectsNonImageContentRegardlessOfClaimedFileType() {
        MediaUploadBusiness business = new MediaUploadBusiness(repository, tempDirectory.toString());
        MockMultipartFile file = new MockMultipartFile("file", "fake.png", "image/png", "not an image".getBytes());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> business.upload("507f1f77bcf86cd799439011", file));

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, exception.getStatusCode());
    }
}
