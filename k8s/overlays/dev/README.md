# Development overlay

This overlay is deployed by a push to the `dev` branch. It targets the pre-created `india-social-dev` namespace, uses the development hostname, starts each workload at one replica, and sets its CPU HPA range to 1–8 replicas.

Before the first push, follow [`../../infra/README.md`](../../infra/README.md), set the GitHub `development` Environment variables, and create each backend's development secret at `india-social/dev/<service>` in AWS Secrets Manager. The External Secrets controller creates the Kubernetes secret consumed by the deployment.

Use development to validate a change before promoting it to `prod`. The environment is not intended for production traffic or capacity testing.
