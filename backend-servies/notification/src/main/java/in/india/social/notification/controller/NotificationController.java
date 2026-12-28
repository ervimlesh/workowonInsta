package in.india.social.notification.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/notification")
public class NotificationController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","notification","status","SCAFFOLD","responsibility","In-app inbox, preferences, quiet hours and push/email/SMS dispatch.");
 }
}