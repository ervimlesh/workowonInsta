# Notification
Port: 8093 · Persistence: mysql

In-app inbox, preferences, quiet hours and push/email/SMS dispatch.

REST base: `/api/v1/notification` · Health: `/actuator/health`
Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Implement use cases in `application/`, domain rules in `domain/`, persistence adapters in `repository/`, Kafka adapters in `messaging/`. Never access another service's tables directly.
