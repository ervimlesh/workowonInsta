# Hashtag & Topic
Port: 8091 · Persistence: mysql

Hashtag extraction, normalization, topic aggregation and regional trends.

REST base: `/api/v1/hashtag-topic` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
