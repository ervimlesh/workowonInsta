# Kubernetes deployment

This repository deploys the web app and all 20 Spring services to EKS. `dev` deploys to `india-social-dev`; `prod` deploys to `india-social-prod`. Both environments share the Terraform-created EKS cluster, VPC, and ECR repositories, but have separate Kubernetes namespaces, hostnames, HPA limits, and Secrets Manager paths.

## Deployment flow

1. A pull request to `dev` or `prod` runs `mvn clean verify` for every backend and `npm ci` plus `npm run build` for the web app.
2. A push to either branch builds all 21 Docker images, pushes immutable commit-tagged images to ECR, and applies the matching Kustomize overlay.
3. The workflow waits for External Secrets to sync, then waits for every Deployment rollout.

The workflow is `.github/workflows/platform-cicd.yml`. It uses GitHub OIDC; no AWS access key is stored in GitHub. Protect `prod` and require approval on the GitHub `production` environment before enabling production pushes.

## First-time setup

Follow [infra/README.md](infra/README.md) to provision AWS resources, bootstrap the two namespaces and shared secret store, install cluster controllers, and create the GitHub environment variables. The AWS Load Balancer Controller, External Secrets Operator, Cluster Autoscaler, and ExternalDNS must be installed before the first application deploy. Terraform installs the EKS Metrics Server add-on, which the CPU-based HPAs need.

Add these variables to both GitHub environments (`development` and `production`):

| Variable | Value |
| --- | --- |
| `AWS_ROLE_ARN` | Terraform output `github_actions_role_arn` |
| `AWS_REGION` | Terraform `aws_region` |
| `ECR_REPOSITORY_PREFIX` | Terraform `ecr_repository_prefix` (default `india-social`) |
| `EKS_CLUSTER_NAME` | Terraform output `cluster_name` |
| `SOCIAL_DOMAIN` | Environment hostname, such as `social-dev.example.in` or `social.example.in` |
| `ACM_CERTIFICATE_ARN` | Terraform output `acm_certificate_arn` |

Set the ExternalDNS chart to use Terraform output `external_dns_role_arn`, the configured Route 53 hosted zone, and the matching domain. The hostnames must be covered by the ACM wildcard certificate.

## Runtime configuration and secrets

Never commit credentials. Create one JSON secret in AWS Secrets Manager per backend service, at `india-social/dev/<service>` or `india-social/prod/<service>`. The ExternalSecret manifests under `infra/secrets/` import each JSON key into the matching Kubernetes Secret (`<service>-secrets`). For example, `india-social/dev/social-graph` creates `social-graph-secrets`.

Each JSON object must include every environment variable that service needs. JWT-verifying services must receive the exact same `JWT_SECRET` bytes and matching `JWT_ISSUER` and audience configuration. SQL services need their own `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`; `identity-profile` needs `MONGODB_URI`. Add provider credentials only for services that require them. Prefer workload IAM roles for AWS access; don’t put AWS access keys in these JSON records.

The app ConfigMap points to in-cluster service names and shared Kafka/Redis endpoints. The Terraform in this directory does not provision Kafka, Redis, MongoDB, MySQL, OpenSearch, or media storage. Connect production-grade managed dependencies before production traffic. `k8s/base/ingress.yaml` sends `/api` to the API gateway and `/` to the web service over an ALB with HTTPS redirect.

## Local rendering checks

From the repository root:

```bash
kubectl kustomize k8s/overlays/dev
kubectl kustomize k8s/overlays/prod
```

CI substitutes image URLs, domains, certificate ARN, and External Secrets role before applying. Direct `kubectl apply -k` from a workstation needs the same substitutions and controller CRDs installed first.

## Capacity note

HPA and Cluster Autoscaler provide scaling mechanisms, not a promise of a particular user count. The defaults are starting points. Before large traffic, load-test each endpoint and tune pod requests, HPA metrics and limits, node types and quotas, database partitioning/connection pools, caches, Kafka, media storage/CDN, and observability. The shared cluster and its dependent data services are not sized or validated for one million concurrent users by these manifests alone.
