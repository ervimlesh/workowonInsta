package in.india.social.sharesave;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication
@EnableScheduling
public class ShareSaveApplication {
 public static void main(String[] args) { SpringApplication.run(ShareSaveApplication.class,args); }
}