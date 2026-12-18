locals {
  runtime_env_content = join("\n", compact([
    "DB_PASSWORD=${var.db_password}",
    "JWT_SECRET=${var.jwt_secret}",
    "OTP_EXPOSE_CODE=${var.otp_expose_code ? "true" : "false"}",
    "OTP_REQUIRE_LIVE_DELIVERY=${var.otp_require_live_delivery ? "true" : "false"}",
    "OTP_DEFAULT_COUNTRY_CODE=${var.otp_default_country_code}",
    var.smtp_host != "" ? "SMTP_HOST=${var.smtp_host}" : "",
    var.smtp_host != "" ? "SMTP_PORT=${var.smtp_port}" : "",
    var.smtp_user != "" ? "SMTP_USER=${var.smtp_user}" : "",
    var.smtp_pass != "" ? "SMTP_PASS=${var.smtp_pass}" : "",
    var.smtp_from != "" ? "SMTP_FROM=${var.smtp_from}" : "",
    var.twilio_account_sid != "" ? "TWILIO_ACCOUNT_SID=${var.twilio_account_sid}" : "",
    var.twilio_auth_token != "" ? "TWILIO_AUTH_TOKEN=${var.twilio_auth_token}" : "",
    var.twilio_from_number != "" ? "TWILIO_FROM_NUMBER=${var.twilio_from_number}" : "",
    var.fast2sms_api_key != "" ? "FAST2SMS_API_KEY=${var.fast2sms_api_key}" : "",
  ]))
}

resource "null_resource" "deploy_application" {
  count = var.enabled ? 1 : 0

  triggers = {
    deploy_host     = var.deploy_host
    git_branch      = var.git_branch
    deploy_revision = var.deploy_revision
    env_hash        = sha256(local.runtime_env_content)
    nginx_hash      = var.nginx_conf_hash
    pom_hash        = var.pom_xml_hash
  }

  connection {
    type        = "ssh"
    user        = var.ssh_user
    host        = var.deploy_host
    private_key = file(pathexpand(var.ssh_private_key_path))
    timeout     = "5m"
  }

  provisioner "file" {
    content     = "${local.runtime_env_content}\n"
    destination = "/tmp/hospital-management.env.tf"
  }

  provisioner "remote-exec" {
    inline = [
      "set -euo pipefail",
      "if command -v cloud-init >/dev/null 2>&1; then sudo cloud-init status --wait || true; fi",
      "sudo mv /tmp/hospital-management.env.tf /etc/hospital-management.env",
      "sudo chown root:ubuntu /etc/hospital-management.env",
      "sudo chmod 0640 /etc/hospital-management.env",
      "APP_ROOT=/home/ubuntu/hospital-management-",
      "if [ ! -d \"$APP_ROOT/.git\" ]; then git clone -b '${var.git_branch}' '${var.git_repo_url}' \"$APP_ROOT\"; fi",
      "cd \"$APP_ROOT\" && git fetch origin && git reset --hard 'origin/${var.git_branch}'",
      "cd \"$APP_ROOT/backend\" && chmod +x mvnw && ./mvnw -B clean package -DskipTests",
      "sudo cp \"$APP_ROOT/deploy/nginx.conf\" /etc/nginx/sites-available/hospital-management",
      "sudo ln -sf /etc/nginx/sites-available/hospital-management /etc/nginx/sites-enabled/hospital-management",
      "sudo nginx -t",
      "sudo systemctl daemon-reload",
      "sudo systemctl restart hospital-management hospital-frontend",
      "sudo systemctl reload nginx",
      "for i in $(seq 1 24); do if curl -fsS http://127.0.0.1/api/health >/dev/null; then echo 'Health check passed'; curl -fsS http://127.0.0.1/api/health; exit 0; fi; sleep 3; done",
      "echo 'Health check timed out' >&2; exit 1",
    ]
  }
}
