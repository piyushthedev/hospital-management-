variable "enabled" {
  description = "Enable remote application deployment over SSH."
  type        = bool
  default     = true
}

variable "deploy_host" {
  description = "Public IP or hostname of the target Oracle Cloud Ubuntu instance."
  type        = string
}

variable "ssh_user" {
  description = "SSH user on the target instance."
  type        = string
  default     = "ubuntu"
}

variable "ssh_private_key_path" {
  description = "Path to the SSH private key for remote deployment."
  type        = string
}

variable "git_repo_url" {
  description = "Git repository URL deployed on the server."
  type        = string
  default     = "https://github.com/piyushthedev/hospital-management-.git"
}

variable "git_branch" {
  description = "Git branch to deploy."
  type        = string
  default     = "main"
}

variable "deploy_revision" {
  description = "Optional build/commit SHA passed from CI/CD to trigger rollout."
  type        = string
  default     = ""
}

variable "db_password" {
  description = "PostgreSQL database password for hospital_user."
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "JWT signing secret for backend tokens."
  type        = string
  sensitive   = true
}

variable "otp_expose_code" {
  description = "Expose OTP code in API responses when Demo OTP fallback is active."
  type        = bool
  default     = true
}

variable "otp_require_live_delivery" {
  description = "Require at least one live Email/SMS channel when sending OTPs."
  type        = bool
  default     = false
}

variable "otp_default_country_code" {
  description = "Default dialing code for 10-digit mobile numbers."
  type        = string
  default     = "+91"
}

variable "smtp_host" {
  description = "Optional SMTP server hostname."
  type        = string
  default     = ""
}

variable "smtp_port" {
  description = "SMTP port."
  type        = number
  default     = 587
}

variable "smtp_user" {
  description = "Optional SMTP username."
  type        = string
  default     = ""
}

variable "smtp_pass" {
  description = "Optional SMTP password or Google App Password."
  type        = string
  sensitive   = true
  default     = ""
}

variable "smtp_from" {
  description = "Optional sender address for OTP emails."
  type        = string
  default     = ""
}

variable "twilio_account_sid" {
  description = "Optional Twilio Account SID."
  type        = string
  default     = ""
}

variable "twilio_auth_token" {
  description = "Optional Twilio Auth Token."
  type        = string
  sensitive   = true
  default     = ""
}

variable "twilio_from_number" {
  description = "Optional Twilio sender phone number."
  type        = string
  default     = ""
}

variable "fast2sms_api_key" {
  description = "Optional Fast2SMS API key."
  type        = string
  sensitive   = true
  default     = ""
}

variable "nginx_conf_hash" {
  description = "Content hash of deploy/nginx.conf for trigger tracking."
  type        = string
  default     = ""
}

variable "pom_xml_hash" {
  description = "Content hash of backend/pom.xml for trigger tracking."
  type        = string
  default     = ""
}
