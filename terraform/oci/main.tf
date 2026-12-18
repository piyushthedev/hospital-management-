module "app_deploy" {
  source = "../modules/app_deploy"

  enabled                   = var.enable_app_deploy
  deploy_host               = oci_core_instance.hospital_vm.public_ip
  ssh_user                  = var.ssh_user
  ssh_private_key_path      = var.ssh_private_key_path
  git_repo_url              = var.git_repo_url
  git_branch                = var.git_branch
  deploy_revision           = var.deploy_revision
  db_password               = var.db_password
  jwt_secret                = var.jwt_secret
  otp_expose_code           = var.otp_expose_code
  otp_require_live_delivery = var.otp_require_live_delivery
  otp_default_country_code  = var.otp_default_country_code
  smtp_host                 = var.smtp_host
  smtp_port                 = var.smtp_port
  smtp_user                 = var.smtp_user
  smtp_pass                 = var.smtp_pass
  smtp_from                 = var.smtp_from
  twilio_account_sid        = var.twilio_account_sid
  twilio_auth_token         = var.twilio_auth_token
  twilio_from_number        = var.twilio_from_number
  fast2sms_api_key          = var.fast2sms_api_key
  nginx_conf_hash           = filesha256("${path.module}/../../deploy/nginx.conf")
  pom_xml_hash              = filesha256("${path.module}/../../backend/pom.xml")

  depends_on = [oci_core_instance.hospital_vm]
}
