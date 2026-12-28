package in.india.social.mediaupload.config;

import java.net.URI;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration
public class S3Config {
    @Bean(destroyMethod = "close")
    S3Client s3Client(
            @Value("${app.s3.region:us-east-1}") String region,
            @Value("${app.s3.endpoint:}") String endpoint) {
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create());
        Optional.of(endpoint).filter(value -> !value.isBlank()).ifPresent(value ->
                builder.endpointOverride(URI.create(value))
                        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()));
        return builder.build();
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(
            @Value("${app.s3.region:us-east-1}") String region,
            @Value("${app.s3.endpoint:}") String endpoint) {
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(DefaultCredentialsProvider.create());
        Optional.of(endpoint).filter(value -> !value.isBlank()).ifPresent(value ->
                builder.endpointOverride(URI.create(value))
                        .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build()));
        return builder.build();
    }
}
