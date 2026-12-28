# Frontend applications and backend owners

The main user-facing web app is `web-services/web`. Dashboard and mobile clients are separate projects documented in [`web-services/README.md`](../web-services/README.md).

## Main web app modules

| User journey | Web folder | Backend owner(s) | Starting API namespace |
| --- | --- | --- | --- |
| Sign up, login, profile edit | `web-services/web/src/features/auth`, `profile` | `identity-profile` (source: `backend-servies/user-profile`) | `/api/v1/identity-profile/...` |
| Profile followers/following and relationship actions | `web-services/web/src/features/social-graph`, `profile` | `social-graph` | `/api/v1/social-graph/...` |
| Own/public posts | `web-services/web/src/features/profile`, `posts` | `content-post` | `/api/v1/...` |
| Home feed | `web-services/web/src/features/home` | `feed-timeline`, `feed-ranking`, then domain services | `/api/v1/...` |
| Create post and display media | `web-services/web/src/features/posts` | `content-post`, `media-upload`, `media-processing` | `/api/v1/...` |
| Messaging UI | `web-services/web/src/features/messages` | `direct-messaging`, `realtime-gateway` | `/api/v1/...` and WebSocket |

`web-services/web/src/lib/api.js` creates Axios clients and attaches the browser session bearer token. In local development, the frontend uses same-origin `/api` URLs and Vite proxies them to API Gateway at port 8080. In the cluster, ALB Ingress routes `/api` to API Gateway and `/` to the web service.

The visible feature folders are a starting set, not a claim that all 20 backend domains have a complete UI. See each frontend feature and backend README for current behavior and gaps. The admin, moderator, and super-admin apps are starter shells.

## Suggested local request path

For signup/profile/follow flows, run local MongoDB, MySQL, and Redis; start `user-profile`, `social-graph`, and `api-gateway`; then run `web-services/web`. Configure the same JWT secret and issuer for every token issuer/validator. The [backend README](../backend-servies/README.md) contains ports and service startup guidance.
