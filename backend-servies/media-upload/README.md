# Media Upload Service

Independent Spring Boot service on port `8084`. Its production upload path
uses private S3 objects and MySQL (`media_upload_db`); Flyway migrations and
the transactional Kafka outbox are under `src/main/resources/db/migration`.
Health and Kubernetes probes use `/actuator/health`.

## S3 upload flow

1. Authenticated clients call `POST /api/v1/media/uploads` with `mimeType`,
   `expectedSize`, a 64-character hexadecimal `checksumSha256`, and optional
   `uploadMode` (`AUTO`, `SIMPLE`, or `MULTIPART`).
2. `AUTO` switches to multipart at 100 MiB. A simple upload returns a
   10-minute presigned `PUT` URL bound to the object key, content type, exact
   length, and S3 SHA-256 checksum. Multipart sessions return a URL template
   and clients request individual part URLs at
   `POST /api/v1/media/uploads/{uploadId}/parts/{partNumber}`.
   Use the returned `uploadMethod`, `expectedSize`, and
   `requiredContentType` exactly as signed. Simple PUTs also use the Base64
   `requiredChecksumHeader`; multipart uploads instead use each part response's
   `contentLength` and are checksum-verified after S3 assembles the object.
3. `POST /api/v1/media/uploads/{uploadId}/complete` verifies the S3 object
   size, content type, file signature, and streamed SHA-256. Multipart callers
   supply ordered part numbers and S3 ETags in a `parts` array.
4. Successful objects remain private and quarantined until a scan result with
   `scanStatus` `CLEAN` or `REJECTED` is consumed from
   `MEDIA_SCAN_RESULT_TOPIC` (default `media.processing.results`). Status is
   available from `GET /api/v1/media/{mediaId}/status`.
5. `DELETE /api/v1/media/uploads/{uploadId}` aborts an active upload.
   Expired sessions are periodically aborted/deleted by the service.

The service writes `MediaUploadInitiated`, `MediaUploadCompleted`, and
`MediaRejected` to `media.events` from the same database transaction as the
business change. The outbox publisher retries Kafka failures. Completion
events include the S3 object location and checksum for the media-processing
handoff.

## Configuration and security

Set `JWT_SECRET` (Base64 encoded, at least 32 random bytes),
`JWT_ISSUER`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `MEDIA_S3_BUCKET`, and
`AWS_REGION`. S3 credentials use the AWS default credential chain; on EKS,
grant least-privilege bucket access through the pod's IAM role. Optional
settings include `S3_ENDPOINT` (local S3-compatible development), upload size
limits, multipart threshold, session TTL (5–15 minutes), Kafka topic names,
and cleanup cadence. The bucket must block public access and should enforce
server-side encryption. Configure bucket CORS for browser PUT/part uploads,
including the signed `Content-Type`, `Content-Length`, and checksum headers.
JWT user IDs that are already UUIDs are stored unchanged. Existing Identity
tokens with non-UUID IDs (such as Mongo ObjectIds) are mapped deterministically
to UUIDs for the media service's BINARY(16) ownership columns.

The legacy authenticated `POST /api/v1/media-upload/uploads` local-filesystem
image API remains available for the current web client. It accepts JPEG, PNG,
and GIF up to 10 MB, stores under `MEDIA_STORAGE_DIR`, and exposes the existing
owner-only readiness/content endpoints.

Build and test: `mvn verify` · Run: `mvn spring-boot:run`
