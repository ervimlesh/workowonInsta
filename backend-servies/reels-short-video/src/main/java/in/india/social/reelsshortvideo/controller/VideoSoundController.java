package in.india.social.reelsshortvideo.controller;

import in.india.social.reelsshortvideo.application.ShortVideoService;
import in.india.social.reelsshortvideo.application.ShortVideoService.CreateSound;
import in.india.social.reelsshortvideo.infrastructure.persistence.VideoSound;
import in.india.social.reelsshortvideo.security.CallerIdentity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/video-sounds")
public class VideoSoundController {
    private final ShortVideoService service;
    private final CallerIdentity identity;
    public VideoSoundController(ShortVideoService service, CallerIdentity identity) { this.service = service; this.identity = identity; }
    @GetMapping public List<VideoSound> list(@RequestParam(defaultValue="20") int limit, @RequestParam(defaultValue="0") int offset) { return service.sounds(limit, offset); }
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public VideoSound create(@Valid @RequestBody CreateRequest request, @AuthenticationPrincipal Jwt jwt) {
        return service.createSound(identity.requiredUserId(jwt), new CreateSound(request.title(), request.sourceType(), request.mediaId()));
    }
    @PatchMapping("/{soundId}/rights")
    public VideoSound rights(@PathVariable UUID soundId, @RequestBody RightsRequest request) { return service.setSoundRights(soundId, request.rightsStatus()); }
    public record CreateRequest(@NotBlank @Size(max=150) String title, @NotBlank String sourceType, UUID mediaId) {}
    public record RightsRequest(@NotBlank String rightsStatus) {}
}
