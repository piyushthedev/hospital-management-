output "deployed_host" {
  value = module.app_deploy.deployed_host
}

output "application_url" {
  value = module.app_deploy.application_url
}

output "api_health_url" {
  value = module.app_deploy.api_health_url
}
