# Content / Post

Port: `8083` · Persistence: MySQL (`content_post`) · Health: `/actuator/health`

Owns post metadata and lifecycle. Identity IDs are strings (Mongo ObjectId or
UUID); post, media, and outbox IDs are UUIDs. Media binaries remain in the
media services. JWT identity and ownership are checked server-side, and
cross-service reads use the identity/social-graph APIs rather than their tables.

REST base: `/api/v1`

| Method | Endpoint | Purpose |
|---|---|---|
| `POST` | `/posts` | Create a draft with caption, visibility, media, mentions, location, and comments policy |
| `PATCH` | `/posts/{postId}` | Edit an owned draft or published post |
| `POST` | `/posts/{postId}/publish` | Publish after media readiness and moderation checks |
| `DELETE` | `/posts/{postId}` | Soft-delete an owned post |
| `GET` | `/posts/{postId}` | Fetch a visibility-checked post |
| `GET` | `/me/posts` | List the current user's published posts |
| `GET` | `/me/drafts` | List the current user's drafts |
| `GET` | `/users/{userId}/posts` | List visibility-checked posts for a profile |

The compatibility routes under `/api/v1/content-post` remain available for
the existing web client. Each write and its `content.events` outbox event are
stored transactionally. Flyway applies the schema migrations on startup.

Publishing requires the media-upload readiness API for each attached image
and the trust-safety moderation API; dependency failures are intentionally
fail-closed. Configure `MEDIA_UPLOAD_URL`, `TRUST_SAFETY_URL`,
`IDENTITY_PROFILE_URL`, `SOCIAL_GRAPH_URL`, `JWT_SECRET`, and `DB_URL` for the
deployment. Defaults target local development services and the `content_post`
database.

Build and test: `mvn verify` · Run: `mvn spring-boot:run`
