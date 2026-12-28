# Media Processing Service

Independent Spring Boot worker service on port `8085`. It persists jobs and
rendition metadata in MySQL (`media_processing_db`), reads private source
objects and writes private renditions in S3, and consumes upload completion
events from Kafka. It never reads another service's database.

## Processing flow

The consumer reads the `MediaUploadCompleted` envelope from `media.events`.
It validates the UUIDs, source bucket/key ownership prefix, MIME type, size,
and checksum, then inserts one idempotent job per media ID and job type.
Workers claim due jobs using MySQL row locks, so service replicas do not
process the same job concurrently.

Before producing any public-ready event, a worker streams and verifies the
source object, submits it to a ClamAV `INSTREAM` scanner, then:

* Images: verifies dimensions before decoding, uses the first GIF frame where
  applicable, and writes a center-cropped 320px thumbnail and a bounded
  1080px JPEG feed variant.
* MP4 videos: uses `ffprobe` for duration/dimension metadata, writes a poster
  frame, and creates an HLS master playlist with 480p and 720p H.264/AAC
  adaptive-bitrate playlists and segmented transport-stream objects.

On success it commits `media_variants`, job completion, `MediaReady`, and a
`CLEAN` scan result to the transactional outbox. `MediaReady` goes to
`media.events`; the scan result is sent as a flat JSON message to
`media.processing.results` for media-upload to mark the original ready.
Permanent failures and exhausted retries commit `MediaFailed` and a `REJECTED`
scan result. Transient S3, scanner, and worker failures use exponential retry
backoff; stale worker claims are recovered. An operator can replay a failed
media job through the internal endpoint.

## API

* `GET /api/v1/media-processing/jobs/{jobId}` — job status.
* `POST /internal/v1/media-processing/{mediaId}/retry` — replay a failed job.

Both endpoints require a valid platform JWT with `ADMIN` or `SUPERADMIN` role.
Health/readiness probes are available at `/actuator/health`.

## Runtime configuration

Set the shared Base64 `JWT_SECRET` and `JWT_ISSUER`, `DB_URL`,
`DB_USERNAME`/`DB_PASSWORD`, `MEDIA_S3_BUCKET`, and `AWS_REGION`. The S3 client
uses the AWS default credential chain; use a least-privilege IAM role on EKS.
`MEDIA_RENDITION_BUCKET` can separate generated objects from originals.

The worker requires an internal ClamAV service configured with `CLAMAV_HOST`
and `CLAMAV_PORT`; scanner failure is fail-closed and retried. The Docker image
installs FFmpeg/ffprobe. Source bytes, image pixels, video duration, subprocess
time, concurrency, retry count, and temporary storage are bounded by
configuration. The Kubernetes deployment mounts a size-limited temporary
workspace and runs as non-root with a read-only root filesystem.

Build and test: `mvn clean verify` · Run: `mvn spring-boot:run`
