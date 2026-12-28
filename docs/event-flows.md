# Connected service flows

1. **Publish post:** Client → API Gateway → Identity auth → Content/Post validates → Media Upload creates presigned S3 URL → S3 upload → MediaUploaded event → Media Processing scans/transcodes → MediaReady → Content/Post publishes → Kafka PostPublished → Feed Timeline/Ranking, Search, Hashtag and Notification consume.
2. **Load feed:** Client → API Gateway → Feed Timeline fetches candidates from Social Graph/Community references → Feed Ranking scores → Content/Post visibility hydration → cursor response. Redis caches hot fragments with bounded TTL.
3. **Like/comment:** Client → Like/Reaction or Comment → transaction + outbox → Kafka event → Notification, feed counters and analytics consumers. Require idempotency keys.
4. **Send message:** Client WebSocket → Real-Time Gateway auth → Direct Messaging persists → Kafka MessageSent → recipient fan-out → delivery/read receipts → WebSocket/push.
5. **Search:** Profile/Post/Hashtag events → Search indexer → OpenSearch. Search applies privacy/visibility filters and hydrates canonical records from owning services.
6. **Story lifecycle:** Stories service stores expiry; worker emits StoryExpired; delete unreferenced S3 media only after retention and reference checks.

## Event envelope
`eventId`, `eventType`, `schemaVersion`, `occurredAt`, `producer`, `aggregateId`, `traceId`, `payload`. Use schema compatibility checks and versioned contracts. Use Saga choreography/orchestration with compensating actions for multi-service workflows.
