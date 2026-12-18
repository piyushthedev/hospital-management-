output "cluster_id" {
  description = "OCI OKE Cluster OCID."
  value       = oci_containerengine_cluster.hospital_oke.id
}

output "kubernetes_version" {
  description = "Provisioned Kubernetes version."
  value       = oci_containerengine_cluster.hospital_oke.kubernetes_version
}

output "cluster_endpoint" {
  description = "OKE Kubernetes API endpoint."
  value       = oci_containerengine_cluster.hospital_oke.endpoints[0].kubernetes
}

output "node_pool_id" {
  description = "OKE worker node pool OCID."
  value       = oci_containerengine_node_pool.hospital_nodes.id
}

output "vcn_id" {
  description = "Dedicated OKE VCN OCID."
  value       = oci_core_vcn.oke_vcn.id
}

output "kubeconfig_command" {
  description = "Run this OCI CLI command to configure kubectl for this OKE cluster."
  value       = "oci ce cluster create-kubeconfig --cluster-id ${oci_containerengine_cluster.hospital_oke.id} --file ~/.kube/config --region ${var.region} --token-version 2.0.0"
}
