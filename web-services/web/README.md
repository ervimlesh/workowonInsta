# Public web app

This is the main browser application. It is a React/Vite project under `web-services/web`; the API Gateway is its normal backend entry point.

## Run locally

Requirements: Node.js 22 and npm.

```bash
npm ci
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api/*` to `http://localhost:8080` by default. Override the proxy target with `VITE_DEV_API_URL` if the gateway uses another local URL. The backend services also use `WEB_ORIGIN=http://localhost:5173` for CORS.

Before testing authenticated flows, start MongoDB, MySQL, and Redis, then run Identity/Profile (`backend-servies/user-profile`), Social Graph (`backend-servies/social-graph`), and API Gateway (`backend-servies/api-gateway`). Use one shared `JWT_SECRET` and `JWT_ISSUER` in all three. See the [backend run guide](../../backend-servies/README.md).

## Build and lint

```bash
npm ci
npm run lint
npm run build
npm run preview
```

`npm run preview` serves the production build locally. It is not a production web server. The container build uses the Dockerfile in this directory and serves `dist` through Nginx on port 8080.

## Code map

| Path | Purpose |
| --- | --- |
| `src/app` | App routes and page composition |
| `src/features/auth` | Registration, login, and session entry |
| `src/features/profile` | Own and public profile pages, post sections, and profile editing |
| `src/features/social-graph` | Followers/following and relationship actions |
| `src/features/posts` | Post creation and media display |
| `src/features/home` | Home/feed view |
| `src/features/messages` | Messaging UI starter |
| `src/lib/api.js` | Axios clients and profile lookup helper |
| `src/state/session.js` | Client session state |

Profile/account requests use the identity-profile API namespace; relationship and follow actions use the social-graph API namespace. Post reads use the content-post API namespace. The API clients attach the current bearer token from browser session storage; review the production-readiness document before exposing this authentication setup publicly.

## API URLs

By default, all API clients use the current browser origin, so local Vite requests pass through its `/api` proxy. Optional `VITE_API_USER_PROFILE_URL`, `VITE_API_SOCIAL_GRAPH_URL`, `VITE_API_CONTENT_POST_URL`, and `VITE_API_MEDIA_UPLOAD_URL` variables can set explicit API origins. Avoid setting those to backend ports from a public build unless CORS and deployment routing are configured for those origins.

For Kubernetes, the ALB routes `/api` to API Gateway and `/` to this web app. See [`../../k8s/README.md`](../../k8s/README.md) for deployment configuration.
