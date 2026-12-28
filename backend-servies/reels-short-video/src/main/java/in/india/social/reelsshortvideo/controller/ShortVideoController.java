package in.india.social.reelsshortvideo.controller;

import in.india.social.reelsshortvideo.application.ShortVideoService;
import in.india.social.reelsshortvideo.application.ShortVideoService.CreateSound;
import in.india.social.reelsshortvideo.application.ShortVideoService.CreateVideo;
import in.india.social.reelsshortvideo.application.ShortVideoService.ViewResult;
import in.india.social.reelsshortvideo.domain.ShortVideo;
import in.india.social.reelsshortvideo.infrastructure.persistence.VideoSound;
import in.india.social.reelsshortvideo.security.CallerIdentity;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@RestController
@Validated
@RequestMapping("/api/v1/videos")
public class ShortVideoController {
    private final ShortVideoService service;
    private final CallerIdentity identity;
    public ShortVideoController(ShortVideoService service, CallerIdentity identity) { this.service = service; this.identity = identity; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ShortVideo create(@Valid @RequestBody CreateRequest request, @RequestHeader(value="Idempotency-Key", required=false) String key, @AuthenticationPrincipal Jwt jwt) {
        return service.create(identity.requiredUserId(jwt), jwt.getTokenValue(), request.toCommand(), key);
    }
    @GetMapping("/{videoId}")
    public PlaybackResponse get(@PathVariable UUID videoId, @AuthenticationPrincipal Jwt jwt) {
        ShortVideo video = service.get(videoId, identity.optionalUserId(jwt));
        return PlaybackResponse.from(video, service.playbackUrl(video));
    }
    @GetMapping("/feed")
    public List<PlaybackResponse> feed(@RequestParam(defaultValue="20") @Min(1) @Max(100) int limit,
            @RequestParam(defaultValue="0") @Min(0) int offset) {
        return service.feed(limit, offset).stream().map(video -> PlaybackResponse.from(video, service.playbackUrl(video))).toList();
    }
    @PostMapping("/{videoId}/publish")
    public ShortVideo publish(@PathVariable UUID videoId, @AuthenticationPrincipal Jwt jwt) {
        return service.publish(videoId, identity.requiredUserId(jwt), jwt.getTokenValue());
    }
    @PostMapping("/{videoId}/views")
    public ViewResult view(@PathVariable UUID videoId, @Valid @RequestBody ViewRequest request,
            @RequestHeader("Idempotency-Key") String key, @AuthenticationPrincipal Jwt jwt) {
        return service.view(videoId, identity.optionalUserId(jwt), request.sessionId(), request.watchMs(), request.completed(), key);
    }
    public record CreateRequest(@NotNull UUID mediaId, @NotNull @Size(max=2200) String caption,
            UUID soundId, @Min(1) @Max(180000) int durationMs, @NotBlank String visibility) {
        CreateVideo toCommand() { return new CreateVideo(mediaId, caption, soundId, durationMs, visibility); }
    }
    public record ViewRequest(@NotNull UUID sessionId, @Min(0) int watchMs, boolean completed) {}
    public record PlaybackResponse(UUID id, UUID ownerId, String caption, UUID soundId, int durationMs,
            String visibility, String status, String playbackUrl, java.time.Instant publishedAt) {
        static PlaybackResponse from(ShortVideo v, String url) { return new PlaybackResponse(v.id(), v.ownerId(), v.caption(), v.soundId(), v.durationMs(), v.visibility(), v.status(), url, v.publishedAt()); }
    }
}
