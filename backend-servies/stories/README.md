# Stories / Ephemeral Content Service

Spring MVC service for short-lived, audience-controlled stories. The default HTTP port is **8096**. All persistence is owned by this service and uses MySQL 8, Flyway, and JDBC; the service never reads another service's database.

## Build and run

```sh
mvn clean verify
export JWT_SECRET="$(openssl rand -base64 32)"
export DB_URL='jdbc:mysql://localhost:3306/stories?serverTimezone=UTC'
mvn spring-boot:run
```

Required deployment configuration:

| Variable | Purpose |
| --- | --- |
| `JWT_SECRET`, `JWT_ISSUER` | Validate HS256 bearer tokens; token must contain a UUID `userId` claim and a `roles` claim containing `USER`, `ADMIN`, or `SUPERADMIN`. |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL 8 connection. Flyway applies forward migrations at startup. |
| `KAFKA_BOOTSTRAP_SERVERS`, `STORY_EVENTS_TOPIC` | Transactional-outbox event delivery. |
| `MEDIA_UPLOAD_URL` | Media Upload service base URL. |
| `SOCIAL_GRAPH_URL` | Social Graph service base URL. |

Optional settings include `STORY_TTL` (positive, up to 24 hours), `STORY_TOMBSTONE_RETENTION`, `STORY_PURGE_RETENTION`, `STORY_CLEANUP_INTERVAL` (milliseconds), and database pool size. Redis is not used: MySQL expiry indexes and the cleanup worker are the source of truth.

## HTTP API

Swagger UI is at `/swagger-ui.html`; the OpenAPI document is `/v3/api-docs`.

* `POST /api/v1/stories` creates a story with 1–10 media references, an audience policy, and optional custom recipient IDs.
* `GET /api/v1/stories/{storyId}`, `GET /api/v1/stories/users/{ownerId}`, and `GET /api/v1/stories/feed?owners={uuid}&owners={uuid}` return only active stories visible to the caller.
* `POST /api/v1/stories/{storyId}/views` records a view once per viewer/story. Repeated requests succeed without duplicate rows or events.
* `GET /api/v1/stories/{storyId}/viewers` is owner-only.
* `DELETE /api/v1/stories/{storyId}` is owner-only and soft-deletes the story.
* `GET/PUT /api/v1/stories/me/close-friends` lets an owner manage their own close-friends roster (`PUT` body: `{"memberIds":["..."]}`).

Expired/deleted stories return `410 Gone`; inaccessible stories are hidden as `404`. A blocked relationship always denies story visibility. `FOLLOWERS` additionally requires the caller's `following` relationship flag. `CLOSE_FRIENDS` requires membership in the service-owned owner roster. `CUSTOM` recipients are persisted in `story_audience`. All cross-service checks use authenticated HTTP APIs, forwarding the caller's bearer token.

## Media readiness and events

Creation calls `GET {MEDIA_UPLOAD_URL}/api/v1/media-upload/{mediaId}/status` with the caller JWT and accepts media only when `status=READY`, `scanStatus=CLEAN`, and `lifecycleStatus=PUBLISHED`. The Media Upload service's legacy `/readiness` route is not used. Media Processing exposes status by job ID, not media ID, so it is not queried here; readiness is verified using the Media Upload status API.

The story row, items/audience rows, and `StoryPublished` event are committed atomically. `StoryViewed`, `StoryExpired`, and `StoryDeleted` are similarly written to `story_outbox` with their state changes. The scheduled Kafka publisher is at-least-once; consumers should deduplicate using `eventId`. Expiry is checked during every story read and also by the cleanup worker. Expired/deleted rows are retained as tombstones before eventual purge.

Event JSON schema: `src/main/resources/schemas/story-events.schema.json`. Database schema is evolved only with forward Flyway migrations; the original V1 migration remains unchanged.

## Container / Helm

Build the service image with the included `Dockerfile` (container port 8096). Helm chart: `deploy/helm`; supply the database and JWT secret references in values and deploy Kafka, Media Upload, and Social Graph dependencies separately.
