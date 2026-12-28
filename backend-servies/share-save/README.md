# Share / Save

Spring Boot service for saved posts, owner-private saved collections, internal
share references, and revocable, expiring share links. Runs on port `8090`;
persists to MySQL 8 and publishes engagement events to Kafka.

## API

Endpoints are under `/api/v1`. User endpoints require an HS256 JWT with the
configured issuer. User identifiers are read from the `userId` claim.
The service forwards the caller's bearer token to Content Post and never reads
another service's tables. A post can only be saved or shared if Content Post
confirms that it is visible to the caller and has `PUBLISHED` status.

* `PUT /posts/{postId}/save` (optional `{ "collectionId": "..." }`) and
  `DELETE /posts/{postId}/save`
* `GET /users/me/saved?collectionId=...&limit=50&offset=0`
* `POST/GET /collections`, `PATCH/DELETE /collections/{collectionId}`
* `PUT/DELETE /collections/{collectionId}/items/{postId}` to add or remove an
  already-saved post from a collection independently of saving it
* `PUT /posts/{postId}/collection` to move a saved post (null collection clears
  its collection)
* `POST /shares` to record an internal share (`postId`, `channel`, optional
  `recipientId`)
* `POST /share-save/links` to create an expiring share URL; the random secret is
  returned once and only its SHA-256 digest is stored.
  `DELETE /share-save/links/{linkId}` revokes an owned URL.
  `GET /share-save/links/token/{token}` resolves an active URL only after
  Content Post re-checks visibility for the caller.
* `/share-save/capabilities` is public; health and probe endpoints are exposed at
  `/actuator/health`, `/actuator/health/liveness`, and
  `/actuator/health/readiness`.

Share-link lifetime defaults to seven days and is capped by
`SHARE_TOKEN_MAX_TTL` (30 days by default); requests must be at least five
minutes. Events `PostSaved`, `PostUnsaved`, and `PostShared` are inserted into `share_save_outbox` in the same transaction
as the corresponding database mutation and asynchronously retried to
`engagement.events`.

## Configuration

`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (base64-encoded, at least
32 random bytes), `JWT_ISSUER`, `CONTENT_SERVICE_URL`, `KAFKA_BOOTSTRAP_SERVERS`,
`ENGAGEMENT_EVENTS_TOPIC`, `PUBLIC_BASE_URL`, `SHARE_TOKEN_TTL`, and
`SHARE_TOKEN_MAX_TTL`. The service performs Flyway migrations at startup and
uses Hibernate schema validation only.

## Build and run

```sh
mvn clean verify
mvn spring-boot:run
```

The MySQL 8 Testcontainers migration/persistence test is skipped automatically
when Docker is unavailable.
