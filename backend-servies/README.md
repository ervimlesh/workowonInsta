# Backend services

Every service is its own Maven/Spring Boot application under this directory. Run a service from its own folder with `mvn spring-boot:run`; build and verify it with `mvn -B clean verify`. Each service owns its API and data. Do not connect one service directly to another service's database.

## Services and local ports

| Runtime service | Source folder | Port | Data / purpose | Guide |
| --- | --- | ---: | --- | --- |
| API Gateway | `api-gateway` | 8080 | JWT validation, rate limiting, routes | [README](api-gateway/README.md) |
| Identity/Profile | `user-profile` | 8081 | MongoDB; signup, login, profiles | [README](user-profile/README.md) |
| Social Graph | `social-graph` | 8082 | MySQL `social_graph`; follow, unfollow, requests, blocks, suggestions | [README](social-graph/README.md) |
| Content/Post | `content-post` | 8083 | MySQL; post lifecycle and visibility | [README](content-post/README.md) |
| Media Upload | `media-upload` | 8084 | MySQL and object storage; upload lifecycle | [README](media-upload/README.md) |
| Media Processing | `media-processing` | 8085 | MySQL and Kafka; scan/transcode jobs | [README](media-processing/README.md) |
| Feed Timeline | `feed-timeline` | 8086 | MySQL; feed candidates and pagination | [README](feed-timeline/README.md) |
| Feed Ranking | `feed-ranking` | 8087 | MySQL; feed ranking | [README](feed-ranking/README.md) |
| Like/Reaction | `like-reaction` | 8088 | MySQL; reactions and counters | [README](like-reaction/README.md) |
| Comment | `comment` | 8089 | MySQL; comments and replies | [README](comment/README.md) |
| Share/Save | `share-save` | 8090 | MySQL; bookmarks, collections, and shares | [README](share-save/README.md) |
| Hashtag/Topic | `hashtag-topic` | 8091 | MySQL; topic and trend metadata | [README](hashtag-topic/README.md) |
| Search/Discovery | `search-discovery` | 8092 | OpenSearch projection and search APIs | [README](search-discovery/README.md) |
| Notification | `notification` | 8093 | MySQL; inbox and delivery | [README](notification/README.md) |
| Real-Time Gateway | `realtime-gateway` | 8094 | Redis/Kafka; WebSocket and presence | [README](realtime-gateway/README.md) |
| Direct Messaging | `direct-messaging` | 8095 | MySQL; conversations and messages | [README](direct-messaging/README.md) |
| Stories | `stories` | 8096 | MySQL; ephemeral stories | [README](stories/README.md) |
| Reels/Short Video | `reels-short-video` | 8097 | MySQL; short-video metadata | [README](reels-short-video/README.md) |
| Community/Local Hub | `community-local-hub` | 8098 | MySQL; communities and local events | [README](community-local-hub/README.md) |
| Trust/Safety | `trust-safety` | 8099 | MySQL; reports and moderation decisions | [README](trust-safety/README.md) |

## Suggested local startup order

Start the dependencies first from the repository root:

```bash
docker compose -f infra/local/docker-compose.yml up -d
```

For the browser login/profile/follow journey, start Identity/Profile, Social Graph, then API Gateway in separate terminals. Start the web app from `web-services/web` in another terminal. The gateway rate limiter requires Redis; Identity/Profile requires MongoDB; Social Graph requires MySQL. Other services need their own MySQL schema and whichever Kafka, Redis, OpenSearch, or S3-compatible dependency their README lists.

Keep a single `JWT_SECRET` and `JWT_ISSUER` in the root `.env.local` and source that same file in each backend terminal. A token signed by Identity/Profile will be rejected by a service configured with a different secret or issuer. `.env.local` is ignored; `.env.example` is safe reference text and intentionally contains no usable signing key.

## Service layout

Most projects separate HTTP controllers, application use cases, domain rules, repository adapters, messaging, configuration, and security. Some services use a smaller layout. Read the local service README before assuming endpoints, storage, or implementation completeness; the service catalog in [`../docs/service-catalog.md`](../docs/service-catalog.md) describes intended ownership and business boundaries.
