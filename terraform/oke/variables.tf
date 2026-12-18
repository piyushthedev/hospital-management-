variable "tenancy_ocid" {
  description = "OCI tenancy OCID."
  type        = string
}

variable "user_ocid" {
  description = "OCI API user OCID."
  type        = string
}

variable "fingerprint" {
  description = "OCI API signing key fingerprint."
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
  description = "OCI compartment OCID (defaults to tenancy_ocid when empty)."
  type        = string
  default     = ""
}

variable "cluster_name" {
  description = "OKE Kubernetes cluster name."
  type        = string
  default     = "hospital-oke-cluster"
}

variable "kubernetes_version" {
  description = "OKE Kubernetes version (leave empty to auto-select the latest OKE version)."
  type        = string
  default     = ""
}

variable "node_pool_size" {
  description = "Number of worker nodes in the OKE node pool."
  type        = number
  default     = 2
}

variable "node_shape" {
  description = "Compute shape for OKE worker nodes."
  type        = string
  default     = "VM.Standard.E5.Flex"
}

variable "node_ocpus" {
  description = "OCPUs per worker node."
  type        = number
  default     = 1
}

variable "node_memory_gb" {
  description = "Memory in GB per worker node."
  type        = number
  default     = 12
}

variable "node_boot_volume_gb" {
  description = "Boot volume size in GB per worker node."
  type        = number
  default     = 50
}

variable "node_image_id" {
  description = "Optional OKE node image OCID (leave empty to auto-select latest OKE Oracle Linux image)."
  type        = string
  default     = ""
}

variable "ssh_public_key_path" {
  description = "Optional SSH public key path for OKE worker nodes."
  type        = string
  default     = ""
}

variable "vcn_cidr" {
  type    = string
  default = "10.10.0.0/16"
}
