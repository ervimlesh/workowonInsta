package in.india.social.mediaprocessing.infrastructure;

import in.india.social.mediaprocessing.domain.ProcessingException;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ClamAvScanner {
    private final String host;
    private final int port;
    private final int timeoutSeconds;

    public ClamAvScanner(
            @Value("${app.processing.clamav.host:localhost}") String host,
            @Value("${app.processing.clamav.port:3310}") int port,
            @Value("${app.processing.clamav.timeout-seconds:60}") int timeoutSeconds) {
        if (port < 1 || port > 65535 || timeoutSeconds < 1) {
            throw new IllegalArgumentException("ClamAV port and timeout must be positive.");
        }
        this.host = host;
        this.port = port;
        this.timeoutSeconds = timeoutSeconds;
    }

    public void scan(Path file) {
        try (Socket socket = new Socket()) {
            int timeoutMillis = Math.multiplyExact(timeoutSeconds, 1000);
            socket.connect(new InetSocketAddress(host, port), timeoutMillis);
            socket.setSoTimeout(timeoutMillis);
            try (DataOutputStream output = new DataOutputStream(socket.getOutputStream());
                 DataInputStream input = new DataInputStream(socket.getInputStream());
                 InputStream fileInput = Files.newInputStream(file)) {
                output.write("zINSTREAM\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
                byte[] chunk = new byte[64 * 1024];
                int read;
                while ((read = fileInput.read(chunk)) != -1) {
                    output.writeInt(read);
                    output.write(chunk, 0, read);
                }
                output.writeInt(0);
                output.flush();
                String response = readResponse(input);
                if (response.endsWith("OK")) {
                    return;
                }
                if (response.contains("FOUND")) {
                    throw new ProcessingException("MALWARE_DETECTED", "Malware scanner rejected the uploaded object.", true);
                }
                throw new ProcessingException(
                        "SCANNER_ERROR", "Malware scanner returned an invalid response.", false);
            }
        } catch (ProcessingException exception) {
            throw exception;
        } catch (IOException | ArithmeticException exception) {
            throw new ProcessingException(
                    "SCANNER_UNAVAILABLE", "Malware scanner is unavailable.", false, exception);
        }
    }

    private String readResponse(DataInputStream input) throws IOException {
        StringBuilder response = new StringBuilder(128);
        int value;
        while ((value = input.read()) != -1 && value != '\n') {
            if (response.length() >= 1024) {
                throw new IOException("ClamAV response exceeded the allowed length.");
            }
            response.append((char) value);
        }
        if (value == -1) {
            throw new IOException("ClamAV closed the connection without a result.");
        }
        return response.toString().trim();
    }
}
