# Identity & Profile

Port: 8081 · Persistence: MongoDB

The service currently supports email/password registration and login, JWT access
tokens, and the authenticated current-user profile. Registration always assigns
the `USER` role. Email confirmation and OAuth are not part of this flow.

REST base: `/api/v1/identity-profile` · Health: `/actuator/health`

| Method | Endpoint | Access |
|---|---|---|
| `POST` | `/auth/register` | Public |
| `POST` | `/auth/login` | Public |
| `GET` | `/auth/me` | Authenticated |
| `PATCH` | `/auth/me` | Update authenticated display name |
| `GET` | `/user/{id}` | Active public profile (display name and handle only) |
| `GET` | `/user/profiles?ids={id1,id2,...}` | Active public profiles for graph connections |
| `GET` | `/user/discover?limit=50` | Authenticated; active public names and handles, up to 100 |
| Any | `/admin/**` | `ADMIN` or `SUPERADMIN` |
| Any | `/superadmin/**` | `SUPERADMIN` |
| Any | `/user/**` | Any authenticated role |

JWT signing requires `JWT_SECRET`, a Base64-encoded secret containing at least
32 random bytes. For local development, generate one with
`openssl rand -base64 32`. `JWT_ISSUER` and `JWT_EXPIRATION_SECONDS` are
optional; the default token lifetime is one hour. Set `WEB_ORIGIN` when the
frontend is served from a different origin.

Build: `mvn clean verify` · Run: `mvn spring-boot:run`

Controllers handle HTTP concerns, use cases and account rules live in
`business/`, profile records live in `domain/`, and MongoDB access lives in
`repository/`. Never access another service's tables directly.
