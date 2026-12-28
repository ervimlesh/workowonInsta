package in.india.social.communitylocalhub.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/community-local-hub")
public class CommunityLocalHubController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","community-local-hub","status","SCAFFOLD","responsibility","City/interest communities, membership, local posts and events.");
 }
}