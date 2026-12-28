# Reels / Short Video Service

Independent Spring Boot service on port `8097`. It owns short video and sound metadata, checks media readiness and moderation before publishing, returns CDN playback metadata, and stores deduplicated view events. Transcoding stays in Media Processing.

## API

- `POST /api/v1/videos` creates a draft. `Idempotency-Key` is accepted.
- `POST /api/v1/videos/{videoId}/publish` checks upload scan state, processing completion, sound rights, and Trust & Safety before publishing.
- `GET /api/v1/videos/{videoId}` returns playback metadata for public videos or their owner.
- `GET /api/v1/videos/feed` returns the public, ready feed.
- `POST /api/v1/videos/{videoId}/views` accepts `sessionId`, `watchMs`, and `completed`; requests require an `Idempotency-Key`.
- `GET /api/v1/video-sounds` lists cleared sounds; `POST` creates a pending sound; admin roles can update its rights.

See [api/openapi.yaml](api/openapi.yaml) for request and response contracts.

## Configuration

MySQL uses Flyway migrations in `src/main/resources/db/migration`. Configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, service URLs, Kafka bootstrap servers, and `CDN_BASE_URL` through the deployment environment. Kafka consumes `MediaReady` from `media.events` and publishes `ShortVideoPublished` and `ShortVideoDeleted` from the transactional outbox on `short-video.events`.

Health and readiness are exposed under `/actuator/health`. Graceful shutdown is enabled for rolling deployments.

Build from this directory with `mvn package`; run locally with `mvn spring-boot:run`.
