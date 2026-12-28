# Data ownership and schema conventions

- `identity-profile` owns MongoDB `users`, `user_settings`, `oauth_accounts`. Schema properties and indexes are under its resources/mongodb folder.
- Each other stateful domain service owns its own MySQL logical database and Flyway migration. No cross-service foreign keys.
- `api-gateway` and `realtime-gateway` are stateless/Redis-Kafka backed; no MySQL schema.
- Search uses OpenSearch as a rebuildable projection; MySQL stores query/click analytics.
- Media binary objects live in S3; SQL stores metadata/object keys only.

## SQL conventions
`BINARY(16)` UUID IDs; `DATETIME(6)` UTC timestamps; `BIGINT` counters; `DECIMAL` scores; `JSON` for flexible payloads; InnoDB/utf8mb4. Add `created_at`, `updated_at`, `version` to mutable aggregate roots. Flyway migrations are forward-only. IDs referencing other services are opaque IDs, not foreign keys.

## Reliability
Implement transactional outbox in each MySQL service before publishing events. Consumers must be idempotent and use inbox/deduplication. Use retries with backoff, DLQ and replay tooling. Do not claim end-to-end exactly-once delivery; design for at-least-once.
