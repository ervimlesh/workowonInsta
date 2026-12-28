# India First Social Platform

A multi-service social application development scaffold. It contains a React web client, 20 Spring Boot backend services, independent admin and moderator web shells, Android and iOS starter projects, local data-service containers, and dev/prod Kubernetes deployment files.

> This is a development scaffold. It is not a production-ready service or a guarantee of capacity for a particular number of users. Read [production readiness](docs/production-readiness.md) before exposing it to real users.

## Start here

- Web client: [`web-services/web/README.md`](web-services/web/README.md)
- Backend service list and local run order: [`backend-servies/README.md`](backend-servies/README.md)
- Per-service APIs and configuration: [`backend-servies/<service>/README.md`](backend-servies/)
- All apps: [`web-services/README.md`](web-services/README.md)
- Local dependency containers: [`infra/local/docker-compose.yml`](infra/local/docker-compose.yml)
- Kubernetes and AWS deployment: [`k8s/README.md`](k8s/README.md)
- Architecture and ownership docs: [`docs/`](docs/)

## Architecture at a glance

```mermaid
flowchart LR
  Browser[React web app<br/>web-services/web] --> Gateway[API Gateway :8080]
  Gateway --> Identity[Identity/Profile<br/>user-profile :8081]
  Gateway --> Graph[Social Graph :8082]
  Gateway --> Content[Content/Post :8083]
  Gateway --> Other[Other domain services :8084-8099]
  Identity --> Mongo[(MongoDB)]
  Graph --> MySQL[(social_graph MySQL DB)]
  Content --> ContentDB[(content_post MySQL DB)]
  Other --> Platform[Kafka / Redis / OpenSearch / S3]
```

The browser talks to the API Gateway. Identity/Profile owns registration, login, and profile data. Social Graph owns following, followers, blocks, and suggestions. The backend source folder is named `user-profile`, while its runtime service and API are named `identity-profile`.

For the profile and suggestions journey, the main code locations are:

| Part | Location | Responsibility |
| --- | --- | --- |
| Browser app | [`web-services/web/src/features`](web-services/web/src/features) | Login, profile, social graph, posts, and page UI |
| API client and session state | [`web-services/web/src/lib`](web-services/web/src/lib), [`web-services/web/src/state`](web-services/web/src/state) | HTTP calls and current session |
| Identity/Profile backend | [`backend-servies/user-profile`](backend-servies/user-profile) | Register/login, issue JWT, profile lookup |
| Social Graph backend | [`backend-servies/social-graph`](backend-servies/social-graph) | Follow/unfollow, graph summary, suggestions |
| Gateway | [`backend-servies/api-gateway`](backend-servies/api-gateway) | JWT checks, rate limits, and routes to backend services |

See [`docs/frontend-module-map.md`](docs/frontend-module-map.md) and [`docs/service-catalog.md`](docs/service-catalog.md) for the complete map.

## Technology and versions

- Java 21 and Maven; Spring Boot versions are set in each service `pom.xml`.
- Node.js 22, React, and Vite for the web apps. Use the checked-in lockfiles with `npm ci`.
- MongoDB for Identity/Profile; each relational domain service owns its own MySQL schema.
- Kafka, Redis, OpenSearch, and S3-compatible media storage for the platform integrations.
- Kubernetes/Kustomize, EKS, ECR, and GitHub Actions OIDC for cloud deployment.

See [`docs/versions.md`](docs/versions.md) and recheck upstream support before production upgrades.

## Local development

### Requirements

Install JDK 21, Maven 3.9+, Node.js 22/npm, and Docker with Compose. Start local infrastructure from the repository root:

```bash
docker compose -f infra/local/docker-compose.yml up -d
```

Those containers are for local development only. The compose file includes local development credentials. Do not reuse them in a shared environment or commit real credentials.

### Share one JWT signing key across services

Identity/Profile signs JWTs; the gateway and backend services validate them. They must use the same `JWT_SECRET` and `JWT_ISSUER`. A different signing key or issuer causes authenticated requests to return `401 Unauthorized`.

Generate a key once with `openssl rand -base64 32`, put it in a local ignored `.env.local` at the repository root, and use that same file when starting each service. Set `JWT_ISSUER=india-first-social` and `WEB_ORIGIN=http://localhost:5173`. Do not paste the key into source code, issues, screenshots, or a public repository. When changing the key, restart all backend services and sign in again to receive a token signed by the new key.

### Start the web app

```bash
cd web-services/web
npm ci
npm run dev
```

Open `http://localhost:5173`. Vite proxies `/api` requests to `http://localhost:8080` by default; set `VITE_DEV_API_URL` if the API Gateway runs elsewhere. More details are in the [web app README](web-services/web/README.md).

### Start backend services separately

Each service is an independent Maven project. For example, start Identity/Profile, Social Graph, and the gateway in three terminals. Start MongoDB, MySQL, and Redis first. Load the same root `.env.local` in each service terminal and set that service's database variables as described in its README.

```bash
cd backend-servies/user-profile
set -a; source ../../.env.local; set +a
mvn spring-boot:run
```

```bash
cd backend-servies/social-graph
set -a; source ../../.env.local; set +a
mvn spring-boot:run
```

```bash
cd backend-servies/api-gateway
set -a; source ../../.env.local; set +a
mvn spring-boot:run
```

Then use the web app. Identity/Profile uses port `8081`, Social Graph `8082`, and API Gateway `8080`. Health checks are available under each service's `/actuator/health`. The gateway uses Redis for rate limiting. Per-service requirements, endpoints, and database names are documented in [`backend-servies/README.md`](backend-servies/README.md) and each service README.

## Build and verify

Run checks from an individual backend directory:

```bash
mvn -B clean verify
```

Run the web check from `web-services/web`:

```bash
npm ci
npm run lint
npm run build
```

The GitHub Actions workflow performs these checks for pull requests to `dev` and `prod`.

## Dev and production deployment

The workflow at [`.github/workflows/platform-cicd.yml`](.github/workflows/platform-cicd.yml) builds all 20 backend images plus the web image, pushes them to ECR with unique immutable tags, and deploys the Kustomize overlay for the branch. `dev` maps to the `india-social-dev` namespace and `prod` maps to `india-social-prod`.

Read [`k8s/README.md`](k8s/README.md) and [`k8s/infra/README.md`](k8s/infra/README.md) before deploying. You must provide your AWS account, GitHub repository, domain/Route 53 zone, cluster, controllers, external managed dependencies, and application secrets. The manifests do not provision the data stores or automatically establish million-user capacity.

## Repository layout

```text
web-services/       Browser, dashboard, Android, and iOS clients
backend-servies/    20 independent Spring Boot services and service READMEs
infra/local/        Local-only MongoDB, MySQL, Redis, Kafka, and OpenSearch
k8s/                Base manifests, dev/prod overlays, Terraform, secret refs
.github/workflows/  Pull request verification, ECR image publishing, deployment
docs/               Service catalog, frontend map, event flows, and operations
```

The existing folder spelling `backend-servies` is intentional for compatibility with this checkout. Keep it as-is in commands and CI paths.
