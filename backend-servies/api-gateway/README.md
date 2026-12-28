# API Gateway

Port: `8080` · Business database: none · Rate-limit store: Redis

The Spring MVC gateway validates the shared JWT issuer/signature, applies a
Redis-backed token bucket per route and user (or client IP), assigns request
correlation IDs, strips client-supplied identity headers, and proxies only
allow-listed `/api/v1` service routes.

Public auth routes: `/api/v1/identity-profile/auth/register` and
`/api/v1/identity-profile/auth/login`. Health is available at
`/actuator/health`. Configure `JWT_SECRET`, `JWT_ISSUER`, `REDIS_HOST`,
`REDIS_PORT`, and the service URL environment variables. Redis is required for
API requests; the gateway fails closed if rate limiting is unavailable.

Build and test: `mvn verify` · Run: `mvn spring-boot:run`
