package in.india.social.hashtagtopic.controller;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/v1/hashtag-topic")
public class HashtagTopicController {
 @GetMapping("/capabilities")
 public Map<String,String> capabilities() {
  return Map.of("service","hashtag-topic","status","SCAFFOLD","responsibility","Hashtag extraction, normalization, topic aggregation and regional trends.");
 }
}