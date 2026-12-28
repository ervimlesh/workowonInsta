# Feed Ranking / Recommendation Service

Port `8087`; MySQL `ranking_db` stores versioned policies, experiment
assignments, per-post feature scores, feedback, and the transactional event
outbox. Redis stores short-lived online feedback features. Build with
`mvn -B clean verify` or `docker build -t feed-ranking .`.

`POST /internal/v1/ranking/score` accepts up to 500 candidates and returns
ranked scores with component-level explanations. Unsafe candidates are
excluded before scoring. Feature inputs are clamped, stale features are
neutralized, and stable experiment assignment is derived from the user and
experiment key. No sensitive demographic attributes are accepted or used.
`GET /api/v1/recommendations/creators` uses Identity discovery and Social Graph
suggestions with the caller's bearer token.

The service consumes `FeedImpression`, `ReactionCreated`/`ReactionRemoved`,
`PostPublished`, and `UserPreferenceUpdated` from the configured topics.
Messages use `{eventId, aggregateId, eventType, payload}` envelopes and are
deduplicated in MySQL. `RankingDecisionLogged` is published from the MySQL
outbox to `ranking.events`.

Configure `JWT_SECRET`, `JWT_ISSUER`, `DB_URL`, Redis, Kafka,
`IDENTITY_PROFILE_URL`, and `SOCIAL_GRAPH_URL`. The policy seed is installed
by Flyway V2. API and event contracts are under `api/` and
`src/main/resources/schemas/`.
