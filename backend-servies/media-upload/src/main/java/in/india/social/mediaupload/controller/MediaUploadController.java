package in.india.social.mediaupload.controller;

import in.india.social.mediaupload.business.MediaUploadBusiness;
import in.india.social.mediaupload.business.S3MediaUploadService;
import in.india.social.mediaupload.dto.CompleteUploadRequest;
import in.india.social.mediaupload.dto.CreateUploadRequest;
import in.india.social.mediaupload.dto.MediaStatusResponse;
import in.india.social.mediaupload.dto.MediaUploadResponse;
import in.india.social.mediaupload.dto.UploadPartResponse;
import in.india.social.mediaupload.dto.UploadSessionResponse;
import in.india.social.mediaupload.security.OwnerIdResolver;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/media-upload")
public class MediaUploadController {
    private final MediaUploadBusiness mediaUploadBusiness;
    private final S3MediaUploadService s3MediaUploadService;
    private final OwnerIdResolver ownerIdResolver;

    public MediaUploadController(
            MediaUploadBusiness mediaUploadBusiness,
            S3MediaUploadService s3MediaUploadService,
            OwnerIdResolver ownerIdResolver) {
        this.mediaUploadBusiness = mediaUploadBusiness;
        this.s3MediaUploadService = s3MediaUploadService;
        this.ownerIdResolver = ownerIdResolver;
    }

    @GetMapping("/capabilities")
    public java.util.Map<String, String> capabilities() {
        return java.util.Map.of(
                "service", "media-upload",
                "status", "ACTIVE",
                "storage", "s3-presigned-and-local-development",
                "formats", "JPEG, PNG, GIF, MP4");
    }

    @PostMapping(value = "/uploads", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public MediaUploadResponse upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file) {
        return mediaUploadBusiness.upload(currentUserId(jwt), file);
    }

    @PostMapping(value = "/uploads", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public UploadSessionResponse initiate(
            @AuthenticationPrincipal Jwt jwt,
            @NotNull @Valid @RequestBody CreateUploadRequest request) {
        return s3MediaUploadService.initiate(currentOwnerId(jwt), request);
    }

    @PostMapping("/uploads/{uploadId}/parts/{partNumber}")
    public UploadPartResponse presignPart(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID uploadId,
            @PathVariable int partNumber) {
        return s3MediaUploadService.presignPart(currentOwnerId(jwt), uploadId, partNumber);
    }

    @PostMapping("/uploads/{uploadId}/complete")
    public MediaStatusResponse complete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID uploadId,
            @Valid @RequestBody(required = false) CompleteUploadRequest request) {
        return s3MediaUploadService.complete(currentOwnerId(jwt), uploadId, request);
    }

    @GetMapping("/{mediaId}/status")
    public MediaStatusResponse status(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID mediaId) {
        return s3MediaUploadService.status(currentOwnerId(jwt), mediaId);
    }

    @DeleteMapping("/uploads/{uploadId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void abort(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID uploadId) {
        s3MediaUploadService.abort(currentOwnerId(jwt), uploadId);
    }

    @GetMapping("/{mediaId}/readiness")
    public MediaUploadBusiness.Readiness readiness(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @NotBlank String mediaId) {
        return mediaUploadBusiness.readiness(currentUserId(jwt), mediaId);
    }

    @GetMapping("/{mediaId}/content")
    public ResponseEntity<byte[]> content(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable @NotBlank String mediaId) {
        MediaUploadBusiness.StoredImage image = mediaUploadBusiness.content(currentUserId(jwt), mediaId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .contentLength(image.bytes().length)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .body(image.bytes());
    }

    private String currentUserId(Jwt jwt) {
        return jwt.getClaimAsString("userId");
    }

    private UUID currentOwnerId(Jwt jwt) {
        String userId = jwt == null ? null : jwt.getClaimAsString("userId");
        return ownerIdResolver.resolve(userId);
    }
}
