# Like / Reaction
Port: 8088 · Persistence: mysql

Idempotent reactions, reaction history, counters and domain events.

REST base: `/api/v1/like-reaction` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
