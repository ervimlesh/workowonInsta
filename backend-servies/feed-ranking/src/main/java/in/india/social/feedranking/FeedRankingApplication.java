package in.india.social.feedranking;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class FeedRankingApplication {
    public static void main(String[] args) {
        SpringApplication.run(FeedRankingApplication.class, args);
    }
}