# Direct Messaging
Port: 8095 · Persistence: mysql

Conversations, group membership, messages, receipts and attachments.

REST base: `/api/v1/direct-messaging` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
