# Trust & Safety

Port: `8099` · Persistence: MySQL (`trust_safety`) · Health: `/actuator/health`

`POST /api/v1/trust-safety/moderation/check` verifies that the authenticated
author matches the submission, applies basic spam checks, and persists a
decision plus a SHA-256 caption digest. The initial rule set is a development
baseline, not a complete policy classifier or a substitute for human review.
Production deployments should replace it with the approved Trust & Safety
policy pipeline.

Configure `JWT_SECRET`, `JWT_ISSUER`, and the service's `DB_URL`,
`DB_USERNAME`, and `DB_PASSWORD`. Flyway applies the moderation decision
migration on startup.

Build and test: `mvn verify` · Run: `mvn spring-boot:run`
