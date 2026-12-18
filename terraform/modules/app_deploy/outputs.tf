output "deployed_host" {
  description = "Host IP targeted by the deployment."
  value       = var.enabled ? var.deploy_host : null
}

output "application_url" {
  description = "Public HTTP URL of the deployed application."
  value       = var.enabled ? "http://${var.deploy_host}" : null
}

output "api_health_url" {
  description = "Health check endpoint URL."
  value       = var.enabled ? "http://${var.deploy_host}/api/health" : null
}
