# AWS image publishing and deployment

The end-to-end workflow is [`.github/workflows/platform-cicd.yml`](../.github/workflows/platform-cicd.yml). Pull requests to `dev` and `prod` verify each backend with Maven and the public web app with npm. A push to either branch builds all 20 backend images and the web image, pushes unique immutable tags to ECR, and deploys the corresponding Kubernetes overlay.

## AWS setup

Use [`k8s/infra/README.md`](../k8s/infra/README.md) and [`k8s/infra/terraform`](../k8s/infra/terraform) to create the ECR repositories, GitHub OIDC provider and role, EKS access entry, and related infrastructure. The GitHub role is limited to the configured GitHub repository and the two deployment namespaces. Do not add long-lived AWS credentials to GitHub Actions secrets.

## GitHub setup

Create GitHub Environments named `development` and `production`. Add these environment variables to both:

| Name | Value |
| --- | --- |
| `AWS_ROLE_ARN` | Terraform output `github_actions_role_arn` |
| `AWS_REGION` | Terraform `aws_region` |
| `ECR_REPOSITORY_PREFIX` | Terraform `ecr_repository_prefix` (default: `india-social`) |
| `EKS_CLUSTER_NAME` | Terraform output `cluster_name` |
| `SOCIAL_DOMAIN` | The environment's host name |
| `ACM_CERTIFICATE_ARN` | Terraform output `acm_certificate_arn` |

Set `SOCIAL_DOMAIN` separately in each environment. Protect the `prod` branch and configure required reviewers and branch restrictions on `production`. Review the workflow before enabling deployment.

## Image sources

The workflow's backend matrix matches the folders under `backend-servies/`. The deployed image called `identity-profile` is built from `backend-servies/user-profile`, because that is the source folder and the service/runtime name is identity-profile. The web image is built from `web-services/web`.

Each image uses a unique tag including branch, commit, workflow run, and retry attempt. ECR repositories are configured immutable so a failed run can be retried without colliding with an earlier image. Workloads use the image tag selected by the deployment workflow; don't manually use `latest` for a production rollout.

Before the first deployment, install the controllers, create the dev/prod namespaces and ClusterSecretStore, and create the service JSON secrets in AWS Secrets Manager. See [`k8s/README.md`](../k8s/README.md) for the exact setup and runtime requirements.
