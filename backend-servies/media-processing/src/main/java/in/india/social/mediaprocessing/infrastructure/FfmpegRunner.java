package in.india.social.mediaprocessing.infrastructure;

import in.india.social.mediaprocessing.domain.ProcessingException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;

@Component
public class FfmpegRunner {
    public String run(List<String> command, Path logPath, Duration timeout) {
        final Process process;
        try {
            process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .redirectOutput(logPath.toFile())
                    .start();
        } catch (IOException exception) {
            throw new ProcessingException("FFMPEG_UNAVAILABLE", "FFmpeg tooling could not be started.", false, exception);
        }
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
                throw new ProcessingException("PROCESSING_TIMEOUT", "Media processing exceeded its time limit.", false);
            }
            String output;
            if (Files.exists(logPath)) {
                try (InputStream log = Files.newInputStream(logPath)) {
                    output = new String(log.readNBytes(4096), java.nio.charset.StandardCharsets.UTF_8);
                }
            } else {
                output = "";
            }
            if (process.exitValue() != 0) {
                String details = output.substring(0, Math.min(output.length(), 500));
                throw new ProcessingException(
                        "FFMPEG_FAILED",
                        details.isBlank() ? "FFmpeg rejected the media input." : details,
                        true);
            }
            return output;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            throw new ProcessingException("PROCESSING_INTERRUPTED", "Media processing was interrupted.", false, exception);
        } catch (IOException exception) {
            throw new ProcessingException("PROCESSING_IO", "Could not read media processor output.", false, exception);
        }
    }
}
