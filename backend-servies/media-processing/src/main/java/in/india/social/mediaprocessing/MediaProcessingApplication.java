package in.india.social.mediaprocessing;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.scheduling.annotation.EnableScheduling
public class MediaProcessingApplication {
    public static void main(String[] args) {
        SpringApplication.run(MediaProcessingApplication.class, args);
    }
}