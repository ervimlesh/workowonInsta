# Feed / Timeline Service

Port `8086`; MySQL `feed_db`; Redis first-page candidate cache. Start with
`mvn spring-boot:run` or build the container with `docker build -t feed-timeline .`.

`GET /api/v1/feed/home?cursor={opaque-user-bound-cursor}&limit=30` returns a
ranked and hydrated page. `POST /internal/v1/feed/rebuild/{userId}` is
restricted to administrators. Both require a valid JWT except health probes.

The service consumes `PostPublished`/`PostDeleted` from `content.events`,
follow/block changes from `social.events`, and privacy changes from
`identity.events`. The event envelope is `{eventId, aggregateId, eventType,
payload}`; follow payloads use `followerId` and `followeeId`, block payloads
use `blockerId` and `blockedId`, and privacy payloads use `userId` and
`privateAccount`. Events are idempotently projected into MySQL. Normal authors
are fanned out on write; authors over `FEED_HIGH_FOLLOWER_THRESHOLD` are added
on read. Content visibility is checked by the Content service with the
requester's bearer token before a post can appear in a response. Author
profiles are read through Identity. Only candidate IDs, never hydrated content,
are cached. Discovery candidates are also hydrated through Content and Identity.

The service publishes `FeedImpression` through a MySQL outbox to `feed.events`.
Upstream services must publish the documented event types on the configured
topics. JWT verification uses the shared base64 `JWT_SECRET` and `JWT_ISSUER`;
continuation tokens are random, user-bound, hashed in MySQL, and expire after
seven days. Configure `DB_URL`, Redis, Kafka, `CONTENT_SERVICE_URL`,
`IDENTITY_PROFILE_URL`, and `FEED_RANKING_URL` for the deployment.

Run `mvn -B clean verify` for tests and packaging. MySQL migrations are under
`src/main/resources/db/migration`; API and event contracts are under `api/`
and `src/main/resources/schemas/`.
