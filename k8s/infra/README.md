# EKS, ECR, and controller setup

The Terraform in `terraform/` creates a three-AZ VPC, EKS managed node group, ECR repositories for all services, GitHub OIDC deployment role, IRSA roles for Cluster Autoscaler, AWS Load Balancer Controller, External Secrets, and (when Route 53 is configured) ExternalDNS. It also requests and DNS-validates a wildcard ACM certificate and installs the EKS Metrics Server add-on.

## Provision the AWS foundation

Requirements: Terraform 1.9+, AWS CLI credentials with permissions to create EKS/IAM/VPC/ECR/ACM/Route 53 resources, and an AWS account with sufficient EKS and EC2 quota.

```bash
cd k8s/infra/terraform
cp terraform.tfvars.example terraform.tfvars
# Edit terraform.tfvars with your AWS region, exact GitHub owner/repository,
# real public Route 53 zone ID, domain, and a reachable EKS API CIDR.
terraform init
terraform fmt -check
terraform validate
terraform plan -out=tfplan
terraform apply tfplan
```

`terraform.tfvars` is local configuration and must not be committed. The example allows public EKS API access because GitHub-hosted runner egress addresses change. Restrict this to a stable self-hosted runner/VPN egress CIDR for stronger network control. EKS still requires IAM authentication. The GitHub role trust is restricted to this repository and the `dev`/`prod` branches or `development`/`production` GitHub environments. The deployment role receives EKS admin access only inside `india-social-dev` and `india-social-prod`; it cannot create namespaces or change cluster-scoped resources. Keep cluster bootstrap on an administrator identity.

When `domain_name` is set, `route53_zone_id` must refer to its public hosted zone. ACM validation records are created by Terraform. Use a `dev.<root-domain>` and a production hostname beneath the root domain so the wildcard certificate covers both.

After apply, record these outputs without committing them to the repository:

```bash
terraform output
aws eks update-kubeconfig --name "$(terraform output -raw cluster_name)" --region "$(terraform output -raw aws_region)"
```

The Terraform output `ecr_repository_urls` contains all 21 image repositories. `github_actions_role_arn`, `external_secrets_role_arn`, `external_dns_role_arn`, and `load_balancer_controller_role_arn` are used below and in GitHub environment variables.

Run the controller commands below from the repository root (`cd ../../..` if you are still in `k8s/infra/terraform`).

## Install cluster controllers once

These commands are bootstrap operations performed by an EKS cluster administrator. Keep chart versions pinned in operational use and update them deliberately. Before installing, check chart compatibility for the `kubernetes_version` selected in Terraform.

### AWS Load Balancer Controller

Terraform creates its IRSA role and policy. Install the chart with that role on its service account (AWS documents the current chart/controller flow [here](https://docs.aws.amazon.com/eks/latest/userguide/lbc-helm.html)):

```bash
helm repo add eks https://aws.github.io/eks-charts
helm repo update eks
helm upgrade --install aws-load-balancer-controller eks/aws-load-balancer-controller \
  --namespace kube-system \
  --set clusterName="$(terraform -chdir=k8s/infra/terraform output -raw cluster_name)" \
  --set serviceAccount.create=true \
  --set serviceAccount.name=aws-load-balancer-controller \
  --set-string serviceAccount.annotations.eks\\.amazonaws\\.com/role-arn="$(terraform -chdir=k8s/infra/terraform output -raw load_balancer_controller_role_arn)" \
  --version 3.6.3
```

### External Secrets Operator

Install the chart and CRDs before applying either application overlay. Terraform creates the IRSA role, and both the service account annotation and ClusterSecretStore use that role through EKS OIDC. The manifests use the current `external-secrets.io/v1` API; use an operator release that serves it and supports your EKS Kubernetes version. Check the [operator release compatibility table](https://external-secrets.io/latest/introduction/stability-support/):

```bash
helm repo add external-secrets https://charts.external-secrets.io
helm repo update external-secrets
helm upgrade --install external-secrets external-secrets/external-secrets \
  --namespace external-secrets --create-namespace \
  --set installCRDs=true \
  --set serviceAccount.create=true \
  --set serviceAccount.name=external-secrets \
  --set-string serviceAccount.annotations.eks\\.amazonaws\\.com/role-arn="$(terraform -chdir=k8s/infra/terraform output -raw external_secrets_role_arn)"
```

### Namespace and shared secret store bootstrap

Run this once as an EKS cluster administrator after External Secrets is ready. It creates the namespace-scoped deployment targets and shared ClusterSecretStore. The GitHub workflow cannot modify these cluster-scoped resources:

```bash
kubectl apply -f k8s/infra/namespaces/dev.yaml -f k8s/infra/namespaces/prod.yaml
sed -i "s|REPLACE_WITH_AWS_REGION|$(terraform -chdir=k8s/infra/terraform output -raw aws_region)|" k8s/infra/secrets/cluster-secret-store.yaml
kubectl apply -f k8s/infra/secrets/cluster-secret-store.yaml
kubectl wait clustersecretstore/platform-aws-secrets --for=condition=Ready --timeout=2m
```

If you keep the repository read-only during bootstrap, render the region replacement in a temporary checkout or apply a generated copy of the ClusterSecretStore manifest.

### Cluster Autoscaler

Install one Cluster Autoscaler matching the EKS Kubernetes minor version. Terraform creates the IRSA role and the tagged managed node group it scales:

```bash
helm repo add autoscaler https://kubernetes.github.io/autoscaler
helm repo update autoscaler
helm upgrade --install cluster-autoscaler autoscaler/cluster-autoscaler \
  --namespace kube-system \
  --set cloudProvider=aws \
  --set autoDiscovery.clusterName="$(terraform -chdir=k8s/infra/terraform output -raw cluster_name)" \
  --set awsRegion="$(terraform -chdir=k8s/infra/terraform output -raw aws_region)" \
  --set rbac.serviceAccount.create=true \
  --set rbac.serviceAccount.name=cluster-autoscaler \
  --set-string rbac.serviceAccount.annotations.eks\\.amazonaws\\.com/role-arn="$(terraform -chdir=k8s/infra/terraform output -raw cluster_autoscaler_role_arn)"
```

### ExternalDNS

When Route 53 is configured, install ExternalDNS with the Terraform `external_dns_role_arn`, one exact hosted-zone domain filter, and `registry=txt`. Keep `policy=upsert-only` so it does not delete unrelated records. The chart is maintained by Kubernetes SIGs; see its [values and installation docs](https://kubernetes-sigs.github.io/external-dns/latest/charts/external-dns/). Replace `example.in` with the Terraform `domain_name` value:

```bash
helm repo add external-dns https://kubernetes-sigs.github.io/external-dns/
helm repo update external-dns
helm upgrade --install external-dns external-dns/external-dns \
  --namespace kube-system \
  --set provider.name=aws \
  --set 'sources[0]=ingress' \
  --set 'domainFilters[0]=example.in' \
  --set policy=upsert-only \
  --set registry=txt \
  --set txtOwnerId="$(terraform -chdir=k8s/infra/terraform output -raw cluster_name)" \
  --set serviceAccount.create=true \
  --set serviceAccount.name=external-dns \
  --set-string serviceAccount.annotations.eks\\.amazonaws\\.com/role-arn="$(terraform -chdir=k8s/infra/terraform output -raw external_dns_role_arn)"
```

Verify the bootstrap before deploying:

```bash
kubectl get deployment -n kube-system aws-load-balancer-controller cluster-autoscaler
kubectl get deployment -n external-secrets external-secrets
kubectl get apiservice v1beta1.metrics.k8s.io
```

## Configure GitHub

Create GitHub environments named exactly `development` and `production`. Add the variables listed in [`../README.md`](../README.md) to both environments. Values are environment-specific for `SOCIAL_DOMAIN`. Configure `production` with required reviewers and branch restrictions for `prod`. The same Terraform role is assumed by both; the OIDC trust policy accepts only this repository and the two intended branches/environments.

Create the required Secrets Manager JSON objects before the first deployment. The path and required application keys are documented in [`../README.md`](../README.md). Then push a verified commit to `dev`; after validating that environment, merge/promote to `prod`.

## State and production operations

Configure a restricted, encrypted, versioned S3 Terraform backend with S3-native state locking before sharing this stack with a team. Do not store Terraform state in Git. Review EKS version updates, node group rollout, backups, database failover, certificate rotation, controller upgrades, log retention, cost, and AWS service quotas. The CI branch flow and pod/node autoscaling do not provision the platform’s managed data stores or demonstrate million-user capacity.
