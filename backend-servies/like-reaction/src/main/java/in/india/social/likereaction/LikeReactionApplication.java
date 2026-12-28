package in.india.social.likereaction;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LikeReactionApplication {
    public static void main(String[] args) {
        SpringApplication.run(LikeReactionApplication.class, args);
    }
}