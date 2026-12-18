variable "deploy_host" {
  description = "Public IP or hostname of the existing Oracle Cloud VM."
  type        = string
  default     = "129.225.67.7"
}

variable "ssh_user" {
  description = "SSH user on the Oracle Cloud VM."
  type        = string
  default     = "ubuntu"
}

variable "ssh_private_key_path" {
  description = "Path to the SSH private key for remote deployment."
  type        = string
  default     = "~/Downloads/ssh-key-2026-11-16 (1).key"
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
  description = "Optional CI build/commit SHA to force a rollout."
  type        = string
  default     = ""
}

variable "db_password" {
  description = "PostgreSQL database password for hospital_user."
  type        = string
  sensitive   = true
}

variable "jwt_secret" {
  description = "JWT signing secret."
  type        = string
  sensitive   = true
}

variable "otp_expose_code" {
  description = "Expose OTP code in API response for Demo OTP fallback."
  type        = bool
  default     = true
}

variable "otp_require_live_delivery" {
  description = "Require live Email/SMS delivery on OTP send."
  type        = bool
  default     = false
}

variable "otp_default_country_code" {
  description = "Default dialing code for 10-digit mobile numbers."
  type        = string
  default     = "+91"
}

variable "smtp_host" {
  type    = string
  default = ""
}

variable "smtp_port" {
  type    = number
  default = 587
}

variable "smtp_user" {
  type    = string
  default = ""
}

variable "smtp_pass" {
  type      = string
  sensitive = true
  default   = ""
}

variable "smtp_from" {
  type    = string
  default = ""
}

variable "twilio_account_sid" {
  type    = string
  default = ""
}

variable "twilio_auth_token" {
  type      = string
  sensitive = true
  default   = ""
}

variable "twilio_from_number" {
  type    = string
  default = ""
}

variable "fast2sms_api_key" {
  type      = string
  sensitive = true
  default   = ""
}
