package in.india.social.mediaupload;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class MediaUploadApplication {
    public static void main(String[] args) {
        SpringApplication.run(MediaUploadApplication.class, args);
    }
}