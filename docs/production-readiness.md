# Production readiness checklist

- [ ] Threat model authentication, uploads, messaging, moderation and admin surfaces.
- [ ] Implement OIDC, MFA, short-lived access tokens, refresh rotation/revocation and account recovery.
- [ ] Add per-service authorization and resource ownership checks.
- [ ] Implement outbox/inbox, Kafka schema registry, idempotent consumers, DLQ and replay tools.
- [ ] Add service identity/mTLS, Kubernetes network policies and secret rotation.
- [ ] HPA custom metrics: Kafka lag, p95 latency, queue depth; define SLOs and error budgets.
- [ ] Load-test feed fanout, uploads/transcoding, search, chat and notification bursts.
- [ ] Size Redis cluster, Kafka partitions/replication, MySQL replicas/partitioning and OpenSearch.
- [ ] Add OpenTelemetry traces, RED metrics, structured logs, dashboards and alerts.
- [ ] Add S3 lifecycle, malware scanning, signed downloads, CDN cache and origin access control.
- [ ] Implement data export/deletion, retention, consent, moderation appeals and India privacy/legal review.
- [ ] Test backup restore, regional recovery, failover, chaos and incident response.
- [ ] Add unit, integration, contract, e2e, dependency, SAST and container scanning.
- [ ] Replace example secrets, domains, image tags and dev credentials before deployment.
