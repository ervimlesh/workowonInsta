# Social Graph

Port: 8082 · Persistence: MySQL

Stores follow relationships and blocks in its own `social_graph` database. User
IDs are opaque strings from the identity service; this service does not read or
write another service's tables.

REST base: `/api/v1/social-graph` · Health: `/actuator/health`

| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/me/summary` | Current user's graph counts |
| `GET` | `/me/followers` | Accepted followers |
| `GET` | `/me/following` | Accepted following |
| `GET` | `/me/suggestions?candidateIds={id1,id2,...}` | Candidates ranked by mutual follows, excluding follows, pending requests, and blocks (up to 100 IDs) |
| `GET` | `/users/{id}/summary` | Public profile follower/following counts |
| `GET` | `/users/{id}/followers` | Public profile followers |
| `GET` | `/users/{id}/following` | Public profile following |
| `GET` | `/me/requests` | Incoming follow requests |
| `GET` | `/me/blocked` | Blocked users |
| `GET` | `/users/{id}/relationship` | Relationship status for a user ID |
| `POST` | `/users/{id}/follow` | Follow |
| `DELETE` | `/users/{id}/follow` | Unfollow or cancel an outgoing request |
| `POST` | `/users/{id}/requests` | Send a follow request |
| `POST` | `/requests/{id}/accept` | Accept an incoming request |
| `POST` | `/requests/{id}/reject` | Reject an incoming request |
| `DELETE` | `/followers/{id}` | Remove a follower |
| `POST` | `/users/{id}/block` | Block and remove relationships both ways |
| `DELETE` | `/users/{id}/block` | Unblock |
| `POST` | `/users/{id}/follow-back` | Follow a follower back |

All endpoints except capabilities and actuator health require a bearer JWT from
the identity-profile service. Set `JWT_SECRET` to the same Base64-encoded,
32-byte-or-longer key used by that service. `WEB_ORIGIN` defaults to
`http://localhost:5173`.

Local run: `mvn spring-boot:run` (requires MySQL at the configured `DB_URL`,
defaulting to `jdbc:mysql://localhost:3306/social_graph`). `DB_USERNAME` and
`DB_PASSWORD` can override the local-development defaults.

Controllers handle HTTP concerns, use cases and relationship rules live in
`business/`, and SQL access lives in `repository/`.
