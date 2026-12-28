package in.india.social.directmessaging.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/direct-messaging")
public class DirectMessagingController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","direct-messaging","status","SCAFFOLD","responsibility","Conversations, group membership, messages, receipts and attachments.");
 }
}