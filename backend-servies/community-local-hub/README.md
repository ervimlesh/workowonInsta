# Community / Local Hub
Port: 8098 · Persistence: mysql

City/interest communities, membership, local posts and events.

REST base: `/api/v1/community-local-hub` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
