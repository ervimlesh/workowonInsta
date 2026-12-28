package in.india.social.contentpost;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ContentPostApplication {
    public static void main(String[] args) {
        SpringApplication.run(ContentPostApplication.class, args);
    }
}