# Production overlay

This overlay is deployed by a push to the protected `prod` branch. It targets the pre-created `india-social-prod` namespace, applies production host and ConfigMap patches, starts each workload at three replicas, and sets its CPU HPA range to 3–100 replicas.

Before a rollout, complete the cluster and GitHub setup in [`../../infra/README.md`](../../infra/README.md), ensure the external Secrets Manager values point to `india-social/prod/<service>`, and configure the `production` GitHub Environment with required reviewers. Set that environment's `SOCIAL_DOMAIN` to the production hostname covered by the configured ACM certificate.

The overlay is a starting point. It does not size dependencies for large traffic or make the scaffold production-ready by itself. Complete the [production readiness checklist](../../../docs/production-readiness.md), load test, and verify backups and incident recovery first.
