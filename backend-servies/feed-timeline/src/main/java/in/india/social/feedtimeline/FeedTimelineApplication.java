package in.india.social.feedtimeline;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FeedTimelineApplication {
    public static void main(String[] args) {
        SpringApplication.run(FeedTimelineApplication.class, args);
    }
}