package in.india.social.mediaprocessing.controller;

import in.india.social.mediaprocessing.application.ProcessingApplicationService;
import in.india.social.mediaprocessing.dto.ProcessingJobResponse;
import in.india.social.mediaprocessing.dto.RetryJobResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MediaProcessingController {
    private final ProcessingApplicationService processingService;

    public MediaProcessingController(ProcessingApplicationService processingService) {
        this.processingService = processingService;
    }

    @GetMapping("/api/v1/media-processing/capabilities")
    public Map<String, String> capabilities() {
        return Map.of(
                "service", "media-processing",
                "status", "ACTIVE",
                "imageVariants", "THUMBNAIL_320,FEED_1080",
                "videoVariants", "POSTER,VIDEO_480P,VIDEO_720P");
    }

    @GetMapping("/api/v1/media-processing/jobs/{jobId}")
    public ProcessingJobResponse status(@PathVariable UUID jobId) {
        return processingService.status(jobId);
    }

    @PostMapping("/internal/v1/media-processing/{mediaId}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RetryJobResponse retry(@PathVariable UUID mediaId) {
        return processingService.retry(mediaId);
    }
}
