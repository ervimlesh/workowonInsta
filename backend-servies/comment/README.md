# Comment
Port: 8089 · Persistence: mysql

Comments, replies, moderation state, edit/delete and threaded pagination.

REST base: `/api/v1/comment` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
