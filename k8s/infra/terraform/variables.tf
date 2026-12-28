variable "aws_region" {
  description = "AWS region used for EKS, ECR, networking, and ACM."
  type        = string
}

variable "kubernetes_version" {
  description = "EKS Kubernetes minor version available in aws_region."
  type        = string
}

variable "cluster_name" {
  description = "Name of the shared dev/prod EKS cluster."
  type        = string
  default     = "india-social-platform"
}

variable "vpc_cidr" {
  description = "VPC CIDR; reserve enough addresses for pod and node ENIs."
  type        = string
  default     = "10.40.0.0/16"
}

variable "cluster_api_cidrs" {
  description = "CIDRs allowed to reach the EKS public API endpoint. Restrict this to your admin/VPN and runner egress ranges where practical."
  type        = list(string)
  default     = ["0.0.0.0/0"]
}

variable "node_instance_types" {
  description = "On-demand instance types for the managed EKS node group."
  type        = list(string)
  default     = ["m6i.large"]
}

variable "node_min_size" {
  type        = number
  default     = 3
  description = "Minimum nodes across availability zones."
}

variable "node_desired_size" {
  type        = number
  default     = 6
  description = "Initial node count; Cluster Autoscaler adjusts it from pending pods."
}

variable "node_max_size" {
  type        = number
  default     = 60
  description = "Upper bound for Cluster Autoscaler. Capacity and quota must be load tested."
}

variable "high_availability_nat_gateway" {
  type        = bool
  default     = true
  description = "One NAT Gateway per AZ; disable for a lower-cost non-production cluster."
}

variable "github_repository" {
  description = "Exact GitHub repository in owner/name form, used to restrict OIDC trust."
  type        = string
}

variable "create_github_oidc_provider" {
  description = "Create the token.actions.githubusercontent.com IAM provider. Set false when it already exists in this AWS account."
  type        = bool
  default     = true
}

variable "existing_github_oidc_provider_arn" {
  description = "Existing GitHub OIDC provider ARN when create_github_oidc_provider is false."
  type        = string
  default     = ""
}

variable "ecr_repository_prefix" {
  description = "Prefix shared by all ECR repositories."
  type        = string
  default     = "india-social"
}

variable "secret_manager_prefix" {
  description = "AWS Secrets Manager path prefix readable by External Secrets Operator."
  type        = string
  default     = "india-social"
}

variable "domain_name" {
  description = "Optional root DNS name, for example example.in. Creates an ACM wildcard certificate when set."
  type        = string
  default     = ""
}

variable "route53_zone_id" {
  description = "Route 53 public hosted zone ID for domain_name validation. Required when domain_name is set."
  type        = string
  default     = ""
}

variable "secrets_kms_key_arn" {
  description = "Optional customer-managed KMS key ARN for Secrets Manager values."
  type        = string
  default     = ""
}
