variable "tenancy_ocid" {
  description = "OCI tenancy OCID."
  type        = string
}

variable "user_ocid" {
  description = "OCI API user OCID."
  type        = string
}

variable "fingerprint" {
  description = "OCI API key fingerprint."
  type        = string
}

variable "private_key_path" {
  description = "Path to the OCI API private PEM key."
  type        = string
}

variable "region" {
  description = "OCI region identifier."
  type        = string
  default     = "ap-hyderabad-1"
}

variable "compartment_ocid" {
  description = "OCI compartment OCID (defaults to tenancy_ocid if empty)."
  type        = string
  default     = ""
}

variable "availability_domain" {
  description = "Optional Availability Domain name (auto-selected when empty)."
  type        = string
  default     = ""
}

variable "existing_subnet_ocid" {
  description = "Optional existing OCI subnet OCID; leave empty to create VCN + Subnet."
  type        = string
  default     = ""
}

variable "vcn_cidr" {
  type    = string
  default = "10.0.0.0/16"
}

variable "subnet_cidr" {
  type    = string
  default = "10.0.1.0/24"
}

variable "allowed_ssh_cidr" {
  type    = string
  default = "0.0.0.0/0"
}

variable "instance_display_name" {
  type    = string
  default = "hospital-management-vm"
}

variable "instance_shape" {
  type    = string
  default = "VM.Standard.E5.Flex"
}

variable "instance_ocpus" {
  type    = number
  default = 1
}

variable "instance_memory_gb" {
  type    = number
  default = 12
}

variable "boot_volume_size_gb" {
  type    = number
  default = 50
}

variable "ubuntu_version" {
  type    = string
  default = "22.04"
}

variable "ssh_user" {
  type    = string
  default = "ubuntu"
}

variable "ssh_public_key_path" {
  type    = string
  default = "~/.ssh/id_rsa.pub"
}

variable "ssh_private_key_path" {
  type    = string
  default = "~/.ssh/id_rsa"
}

variable "enable_app_deploy" {
  type    = bool
  default = true
}

variable "git_repo_url" {
  type    = string
  default = "https://github.com/piyushthedev/hospital-management-.git"
}

variable "git_branch" {
  type    = string
  default = "main"
}

variable "deploy_revision" {
  type    = string
  default = ""
}

variable "db_name" {
  type    = string
  default = "hospital_db"
}

variable "db_user" {
  type    = string
  default = "hospital_user"
}

variable "db_password" {
  type      = string
  sensitive = true
}

variable "jwt_secret" {
  type      = string
  sensitive = true
}

variable "otp_expose_code" {
  type    = bool
  default = false
}

variable "otp_require_live_delivery" {
  type    = bool
  default = true
}

variable "otp_default_country_code" {
  type    = string
  default = "+91"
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
