output "cluster_name" {
  value = module.eks.cluster_name
}

output "aws_region" {
  value = var.aws_region
}

output "cluster_endpoint" {
  value = module.eks.cluster_endpoint
}

output "github_actions_role_arn" {
  value = aws_iam_role.github_actions.arn
}

output "ecr_repository_urls" {
  value = { for name, repository in aws_ecr_repository.service : name => repository.repository_url }
}

output "cluster_autoscaler_role_arn" {
  value = aws_iam_role.cluster_autoscaler.arn
}

output "load_balancer_controller_role_arn" {
  value = aws_iam_role.load_balancer_controller.arn
}

output "external_secrets_role_arn" {
  value = aws_iam_role.external_secrets.arn
}

output "external_dns_role_arn" {
  value = var.route53_zone_id == "" ? "Set route53_zone_id to create the ExternalDNS IAM role" : aws_iam_role.external_dns[0].arn
}

output "acm_certificate_arn" {
  value = var.domain_name == "" ? "Set domain_name and route53_zone_id to create the certificate" : aws_acm_certificate_validation.platform[0].certificate_arn
}

output "vpc_id" {
  value = module.vpc.vpc_id
}
