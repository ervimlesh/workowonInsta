package in.india.social.mediaprocessing.infrastructure;

import in.india.social.mediaprocessing.domain.ProcessedArtifact;
import in.india.social.mediaprocessing.domain.ProcessedVariant;
import in.india.social.mediaprocessing.domain.ProcessingException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class VideoVariantGenerator {
    private static final String HLS_MIME_TYPE = "application/vnd.apple.mpegurl";

    private final FfmpegRunner runner;
    private final String ffmpegPath;
    private final String ffprobePath;
    private final int maxDurationSeconds;
    private final int jobTimeoutSeconds;

    public VideoVariantGenerator(
            FfmpegRunner runner,
            @Value("${app.processing.ffmpeg:ffmpeg}") String ffmpegPath,
            @Value("${app.processing.ffprobe:ffprobe}") String ffprobePath,
            @Value("${app.processing.max-video-duration-seconds:1800}") int maxDurationSeconds,
            @Value("${app.processing.max-job-duration-seconds:1800}") int jobTimeoutSeconds) {
        this.runner = runner;
        this.ffmpegPath = ffmpegPath;
        this.ffprobePath = ffprobePath;
        this.maxDurationSeconds = maxDurationSeconds;
        this.jobTimeoutSeconds = jobTimeoutSeconds;
    }

    public VideoResult generate(Path source, Path workingDirectory, String mediaId) {
        Map<String, String> probe = probe(source, workingDirectory);
        int width = parsePositiveInt(probe.get("width"), "Video width is invalid.");
        int height = parsePositiveInt(probe.get("height"), "Video height is invalid.");
        long durationMs = parseDurationMs(probe.get("duration"));
        if ((long) width * height > 100_000_000L || durationMs < 1
                || durationMs > maxDurationSeconds * 1000L) {
            throw new ProcessingException("VIDEO_LIMIT_EXCEEDED", "Video dimensions or duration exceed processing limits.", true);
        }

        List<ProcessedVariant> variants = new ArrayList<>(4);
        List<ProcessedArtifact> artifacts = new ArrayList<>();
        Path poster = workingDirectory.resolve("poster.jpg");
        run(List.of(
                ffmpegPath, "-nostdin", "-v", "error", "-ss", "0", "-i", source.toString(),
                "-frames:v", "1", "-vf", "scale='min(1080,iw)':-2",
                "-f", "image2", "-y", poster.toString()),
                workingDirectory.resolve("poster.log"));
        try {
            var posterImage = ImageIO.read(poster.toFile());
            if (posterImage == null) {
                throw new ProcessingException("POSTER_GENERATION_FAILED", "Could not decode generated poster frame.", false);
            }
            addArtifact(artifacts, workingDirectory, poster, mediaId, "POSTER", "image/jpeg");
            variants.add(variant(
                    "POSTER",
                    workingDirectory,
                    poster,
                    mediaId,
                    "image/jpeg",
                    posterImage.getWidth(),
                    posterImage.getHeight(),
                    null,
                    durationMs));
        } catch (IOException exception) {
            throw new ProcessingException("POSTER_GENERATION_FAILED", "Could not read generated poster frame.", false, exception);
        }

        Rendition rendition480 = transcodeHls(
                source, workingDirectory, mediaId, "VIDEO_480P", 480, 900, width, height);
        Rendition rendition720 = transcodeHls(
                source, workingDirectory, mediaId, "VIDEO_720P", 720, 2500, width, height);
        variants.add(rendition480.variant());
        variants.add(rendition720.variant());
        artifacts.addAll(rendition480.artifacts());
        artifacts.addAll(rendition720.artifacts());

        Path masterPlaylist = workingDirectory.resolve("master.m3u8");
        String master = "#EXTM3U\n"
                + "#EXT-X-VERSION:3\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=1100000,RESOLUTION="
                + rendition480.variant().width() + "x" + rendition480.variant().height() + "\n"
                + "video_480p/index.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION="
                + rendition720.variant().width() + "x" + rendition720.variant().height() + "\n"
                + "video_720p/index.m3u8\n";
        try {
            Files.writeString(masterPlaylist, master);
        } catch (IOException exception) {
            throw new ProcessingException("PLAYLIST_WRITE_FAILED", "Could not write adaptive bitrate playlist.", false, exception);
        }
        addArtifact(artifacts, workingDirectory, masterPlaylist, mediaId, "VIDEO_HLS_MASTER", HLS_MIME_TYPE);
        variants.add(variant(
                "VIDEO_HLS_MASTER",
                workingDirectory,
                masterPlaylist,
                mediaId,
                HLS_MIME_TYPE,
                null,
                null,
                null,
                durationMs));

        Map<String, Object> metadata = new HashMap<>();
        metadata.put("sourceWidth", width);
        metadata.put("sourceHeight", height);
        metadata.put("durationMs", durationMs);
        metadata.put("sourceBitrateKbps", parseOptionalInt(probe.get("bit_rate")) / 1000);
        metadata.put("videoCodec", "h264");
        metadata.put("audioCodec", "aac");
        metadata.put("streamingFormat", "HLS");
        return new VideoResult(List.copyOf(variants), List.copyOf(artifacts), Map.copyOf(metadata));
    }

    private Map<String, String> probe(Path source, Path workingDirectory) {
        String output = run(List.of(
                ffprobePath, "-v", "error",
                "-select_streams", "v:0",
                "-show_entries", "stream=width,height,bit_rate:format=duration",
                "-of", "default=noprint_wrappers=1:nokey=0",
                source.toString()),
                workingDirectory.resolve("probe.log"));
        Map<String, String> values = new HashMap<>();
        for (String line : output.split("\\R")) {
            int separator = line.indexOf('=');
            if (separator > 0) {
                values.put(line.substring(0, separator), line.substring(separator + 1).trim());
            }
        }
        return values;
    }

    private Rendition transcodeHls(
            Path source,
            Path workingDirectory,
            String mediaId,
            String code,
            int maxHeight,
            int bitrateKbps,
            int sourceWidth,
            int sourceHeight) {
        String directoryName = code.toLowerCase();
        Path renditionDirectory = workingDirectory.resolve(directoryName);
        try {
            Files.createDirectories(renditionDirectory);
        } catch (IOException exception) {
            throw new ProcessingException("TEMP_STORAGE_UNAVAILABLE", "Could not create HLS workspace.", false, exception);
        }
        Path playlist = renditionDirectory.resolve("index.m3u8");
        Path segments = renditionDirectory.resolve("segment_%03d.ts");
        run(List.of(
                ffmpegPath, "-nostdin", "-v", "error", "-i", source.toString(),
                "-map", "0:v:0", "-map", "0:a:0?",
                "-vf", "scale=-2:'min(" + maxHeight + ",ih)':force_divisible_by=2",
                "-c:v", "libx264", "-preset", "veryfast", "-b:v", bitrateKbps + "k",
                "-maxrate", (bitrateKbps + bitrateKbps / 10) + "k",
                "-bufsize", (bitrateKbps * 2) + "k",
                "-c:a", "aac", "-b:a", "128k", "-threads", "2",
                "-hls_time", "6", "-hls_playlist_type", "vod", "-hls_flags", "independent_segments",
                "-hls_segment_filename", segments.toString(), "-f", "hls", "-y", playlist.toString()),
                workingDirectory.resolve(directoryName + ".log"));

        int outputHeight = Math.max(2, Math.min(sourceHeight, maxHeight) / 2 * 2);
        int outputWidth = Math.max(2, (int) ((long) sourceWidth * outputHeight / sourceHeight) / 2 * 2);
        ProcessedVariant variant = variant(
                code, workingDirectory, playlist, mediaId, HLS_MIME_TYPE,
                outputWidth, outputHeight, bitrateKbps, null);
        List<ProcessedArtifact> artifacts = new ArrayList<>();
        try (Stream<Path> files = Files.walk(renditionDirectory)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String extension = file.getFileName().toString().toLowerCase();
                String mimeType = extension.endsWith(".m3u8") ? HLS_MIME_TYPE : "video/mp2t";
                addArtifact(artifacts, workingDirectory, file, mediaId, code, mimeType);
            }
        } catch (IOException exception) {
            throw new ProcessingException("RENDITION_READ_FAILED", "Could not read generated HLS files.", false, exception);
        }
        return new Rendition(variant, List.copyOf(artifacts));
    }

    private ProcessedVariant variant(
            String code,
            Path workingDirectory,
            Path path,
            String mediaId,
            String mimeType,
            Integer width,
            Integer height,
            Integer bitrate,
            Long durationMs) {
        try {
            return new ProcessedVariant(
                    code,
                    path,
                    objectKey(mediaId, workingDirectory, path),
                    mimeType,
                    width,
                    height,
                    bitrate,
                    durationMs,
                    Files.size(path));
        } catch (IOException exception) {
            throw new ProcessingException("RENDITION_WRITE_FAILED", "Could not read generated video rendition.", false, exception);
        }
    }

    private void addArtifact(
            List<ProcessedArtifact> artifacts,
            Path workingDirectory,
            Path path,
            String mediaId,
            String code,
            String mimeType) {
        try {
            artifacts.add(new ProcessedArtifact(
                    path, objectKey(mediaId, workingDirectory, path), mimeType, code, Files.size(path)));
        } catch (IOException exception) {
            throw new ProcessingException("RENDITION_READ_FAILED", "Could not inspect generated media file.", false, exception);
        }
    }

    private String objectKey(String mediaId, Path workingDirectory, Path path) {
        String relativePath = workingDirectory.toAbsolutePath().normalize()
                .relativize(path.toAbsolutePath().normalize())
                .toString()
                .replace('\\', '/');
        return "media/" + mediaId + "/variants/" + relativePath;
    }

    private String run(List<String> command, Path logPath) {
        return runner.run(command, logPath, Duration.ofSeconds(jobTimeoutSeconds));
    }

    private int parsePositiveInt(String value, String message) {
        try {
            int parsed = Integer.parseInt(value);
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new ProcessingException("INVALID_VIDEO_METADATA", message, true);
    }

    private int parseOptionalInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    private long parseDurationMs(String value) {
        try {
            return Math.round(Double.parseDouble(value) * 1000);
        } catch (NumberFormatException exception) {
            throw new ProcessingException("INVALID_VIDEO_METADATA", "Video duration is invalid.", true, exception);
        }
    }

    public record VideoResult(
            List<ProcessedVariant> variants,
            List<ProcessedArtifact> artifacts,
            Map<String, Object> metadata) {
    }

    private record Rendition(ProcessedVariant variant, List<ProcessedArtifact> artifacts) {
    }
}
