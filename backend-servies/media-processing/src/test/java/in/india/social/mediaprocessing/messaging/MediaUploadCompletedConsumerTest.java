package in.india.social.mediaprocessing.messaging;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import in.india.social.mediaprocessing.domain.MediaProcessingPolicy;
import in.india.social.mediaprocessing.domain.ProcessingJob;
import in.india.social.mediaprocessing.repository.ProcessingRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class MediaUploadCompletedConsumerTest {
    @Mock
    private ProcessingRepository repository;

    @Test
    void enqueuesCompletedUploadAndIgnoresOtherMediaEvents() throws Exception {
        UUID mediaId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        when(repository.enqueue(any(ProcessingJob.class))).thenAnswer(invocation ->
                ((ProcessingJob) invocation.getArgument(0)).id());
        MediaUploadCompletedConsumer consumer = new MediaUploadCompletedConsumer(
                JsonMapper.builder().build(), new MediaProcessingPolicy(10_000), repository);
        String payload = """
                {"eventType":"MediaUploadCompleted","payload":{
                  "mediaId":"%s","ownerId":"%s","s3Bucket":"source",
                  "s3ObjectKey":"%s/%s","mimeType":"image/png","sizeBytes":100,
                  "checksumSha256":"%s"}}
                """.formatted(mediaId, ownerId, ownerId, mediaId, "a".repeat(64));

        consumer.onEvent(payload);
        ArgumentCaptor<ProcessingJob> job = ArgumentCaptor.forClass(ProcessingJob.class);
        verify(repository).enqueue(job.capture());
        assertEquals(mediaId, job.getValue().mediaId());
        assertEquals("IMAGE", job.getValue().jobType());
        assertEquals("QUEUED", job.getValue().status());

        consumer.onEvent("{\"eventType\":\"MediaUploadInitiated\",\"payload\":{}}");
        verify(repository, times(1)).enqueue(any(ProcessingJob.class));
    }
}
