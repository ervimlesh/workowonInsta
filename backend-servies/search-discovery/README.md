# Search & Discovery

Independent Spring Boot service on port `8092`. OpenSearch is a rebuildable
projection, never the source of truth. The service consumes profile, content,
hashtag/topic, community, social-graph, and trust-and-safety events and serves
search results only after canonical Identity/Content visibility checks.

## API

The public API is documented in [`api/openapi.yaml`](api/openapi.yaml). All
search and discovery endpoints require a user JWT:

* `GET /api/v1/search/people?q=...`
* `GET /api/v1/search/posts?q=...`
* `GET /api/v1/search/suggest?q=...`
* `GET /api/v1/discovery/creators`

Query text is length-bounded and treated as structured search text, not raw
OpenSearch query syntax. Search excludes private/unsearchable profiles,
non-public or unapproved posts, and users blocked by the caller. Search results
are rechecked with the owning service before returning. Locality boosts are
used only when the JWT contains `coarseLocalityOptIn: true`.

`POST /internal/v1/search/reindex/{alias}` rebuilds a versioned index and swaps
its alias only after OpenSearch reports a successful reindex. This route is
restricted to administrators. Health/readiness probes are available under
`/actuator/health`.

## Indexing

Aliases `people`, `posts`, `topics`, and `communities` point to versioned
indices. Templates are installed at startup. The consumer expects JSON event
envelopes described by
[`src/main/resources/schemas/search-index-event.schema.json`](src/main/resources/schemas/search-index-event.schema.json)
and consumes the topic list configured by `SEARCH_INDEX_TOPICS`. Projection
documents contain source identifiers and `indexVersion`; they are disposable
and must not be used as authoritative profile or post data.

## Configuration

Set `JWT_SECRET` to the shared Base64-encoded HS256 key (at least 32 random
bytes) and `JWT_ISSUER` to the identity issuer. Other environment variables:

| Variable | Default | Purpose |
| --- | --- | --- |
| `OPENSEARCH_URL` | `http://localhost:9200` | OpenSearch endpoint |
| `OPENSEARCH_USERNAME`, `OPENSEARCH_PASSWORD` | empty | Optional HTTP Basic credentials |
| `OPENSEARCH_INDEX_VERSION` | `1` | Initial backing-index version |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka brokers |
| `KAFKA_CONSUMER_GROUP` | `search-discovery-indexer-v1` | Consumer group |
| `SEARCH_INDEX_TOPICS` | identity/content/hashtag/community/social/trust-safety topics | Comma-separated topics |
| `IDENTITY_PROFILE_URL` | `http://identity-profile:8081` | Canonical profile API |
| `CONTENT_SERVICE_URL` | `http://content-post:8083` | Canonical post API |
| `SOCIAL_GRAPH_URL` | `http://social-graph:8082` | Block and visibility API |
| `SEARCH_MAX_PAGE_SIZE` | `50` | Maximum page size |
| `WEB_ORIGIN` | `http://localhost:5173` | CORS origin |

The service has no relational database or Flyway migrations by design.

## Build and run

```sh
mvn clean verify
mvn spring-boot:run
```

Start OpenSearch 2.x and Kafka before running the application. Kubernetes
deployment defaults and secret references are in `deploy/helm/`.
