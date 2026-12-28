# Repository map

```text
web-services/
  web/                 Main React/Vite browser app
  admin/               Admin dashboard starter
  moderator/           Moderator dashboard starter
  super-admin/         Super-admin dashboard starter
  android/             Kotlin Android starter
  ios/                 SwiftUI iOS starter
backend-servies/
  api-gateway/         Public API edge, JWT checks, routing, Redis limits
  user-profile/        Runtime service named identity-profile
  social-graph/        Follow, unfollow, requests, blocks, suggestions
  <other domains>/     17 additional Spring Boot services
infra/local/           Local MongoDB, MySQL, Redis, Kafka, OpenSearch containers
k8s/
  base/                Shared ConfigMap, ALB Ingress, PDB resources
  services/            Deployment, ClusterIP Service, CPU HPA per workload
  overlays/dev/        Development namespace/domain/capacity patches
  overlays/prod/       Production namespace/domain/capacity patches
  infra/terraform/     AWS VPC, EKS, ECR, IAM, and ACM/Route53 foundations
.github/workflows/     Verify, publish images, deploy dev/prod
docs/                  Architecture, service ownership, event and readiness docs
```

## Main profile and follow journey

1. `web-services/web` loads the UI and sends requests to `/api/...` through Vite locally or the ALB in Kubernetes.
2. `backend-servies/api-gateway` is the browser's backend entry point. It validates bearer tokens and routes requests to the service that owns the API.
3. `backend-servies/user-profile` is the source directory for runtime service `identity-profile` (port 8081). It owns registration, login, JWT issuance, and user profiles in MongoDB.
4. `backend-servies/social-graph` (port 8082) owns followers, following, suggestions, follow requests, blocks, and relationship state in its MySQL database.
5. `backend-servies/content-post` (port 8083) owns post metadata and visibility. Other services own their domains and data.

The browser feature and service map is in [`frontend-module-map.md`](frontend-module-map.md). Service ports, ownership, and links to each service guide are in [`../backend-servies/README.md`](../backend-servies/README.md) and [`service-catalog.md`](service-catalog.md).

## Runtime and environment layout

Each backend folder is an independent Maven build. Frontend apps are independent npm projects. Local dependencies are started with `docker compose -f infra/local/docker-compose.yml up -d`. Dev and prod Kubernetes overlays target separate pre-created namespaces and use images published to ECR by the GitHub workflow.

Keep the folder spelling `backend-servies` in commands and automation; paths in this checkout and workflow use that existing spelling.
