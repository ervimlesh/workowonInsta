package in.india.social.realtimegateway.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/realtime-gateway")
public class RealtimeGatewayController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","realtime-gateway","status","SCAFFOLD","responsibility","WebSocket auth, presence, typing indicators and event fan-out.");
 }
}