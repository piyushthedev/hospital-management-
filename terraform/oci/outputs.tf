output "instance_ocid" {
  description = "OCI OCID of the Hospital Management compute instance."
  value       = oci_core_instance.hospital_vm.id
}

output "vcn_ocid" {
  description = "OCI VCN OCID (if created by Terraform)."
  value       = local.create_network ? oci_core_vcn.hospital_vcn[0].id : null
}

output "subnet_ocid" {
  description = "OCI subnet OCID attached to the compute instance."
  value       = local.resolved_subnet_id
}

output "public_ip" {
  description = "Public IP address of the provisioned Hospital Management server."
  value       = oci_core_instance.hospital_vm.public_ip
}

output "application_url" {
  description = "Public HTTP URL of the Hospital Management application."
  value       = "http://${oci_core_instance.hospital_vm.public_ip}"
}

output "api_health_url" {
  description = "Spring Boot health endpoint URL."
  value       = "http://${oci_core_instance.hospital_vm.public_ip}/api/health"
}
