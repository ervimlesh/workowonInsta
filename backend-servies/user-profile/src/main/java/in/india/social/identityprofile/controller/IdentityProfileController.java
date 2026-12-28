package in.india.social.identityprofile.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/identity-profile")
public class IdentityProfileController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","identity-profile","status","ACTIVE","responsibility","Email/password registration and login, JWT verification, and user profiles.");
 }
}