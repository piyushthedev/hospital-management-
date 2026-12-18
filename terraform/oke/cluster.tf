data "oci_identity_availability_domains" "ads" {
  compartment_id = var.tenancy_ocid
}

data "oci_containerengine_cluster_option" "oke" {
  cluster_option_id = "all"
  compartment_id    = local.effective_compartment_ocid
}

data "oci_containerengine_node_pool_option" "oke" {
  node_pool_option_id = "all"
  compartment_id      = local.effective_compartment_ocid
}

locals {
  k8s_version = var.kubernetes_version != "" ? var.kubernetes_version : element(
    reverse(data.oci_containerengine_cluster_option.oke.kubernetes_versions),
    0
  )

  oke_matching_images = [
    for s in data.oci_containerengine_node_pool_option.oke.sources : s.image_id
    if s.source_type == "IMAGE" && can(regex("Oracle-Linux-8.*-OKE-${replace(local.k8s_version, "v", "")}", s.source_name))
  ]

  oke_fallback_images = [
    for s in data.oci_containerengine_node_pool_option.oke.sources : s.image_id
    if s.source_type == "IMAGE" && can(regex("Oracle-Linux-8.*-OKE-", s.source_name))
  ]

  resolved_node_image_id = var.node_image_id != "" ? var.node_image_id : (
    length(local.oke_matching_images) > 0 ? local.oke_matching_images[0] : local.oke_fallback_images[0]
  )
}

resource "oci_containerengine_cluster" "hospital_oke" {
  compartment_id     = local.effective_compartment_ocid
  kubernetes_version = local.k8s_version
  name               = var.cluster_name
  vcn_id             = oci_core_vcn.oke_vcn.id
  type               = "ENHANCED_CLUSTER"

  endpoint_config {
    is_public_ip_enabled = true
    subnet_id            = oci_core_subnet.oke_api_subnet.id
  }

  options {
    service_lb_subnet_ids = [oci_core_subnet.oke_lb_subnet.id]

    add_ons {
      is_kubernetes_dashboard_enabled = false
      is_tiller_enabled               = false
    }

    kubernetes_network_config {
      pods_cidr     = "10.244.0.0/16"
      services_cidr = "10.96.0.0/16"
    }
  }
}

resource "oci_containerengine_node_pool" "hospital_nodes" {
  cluster_id         = oci_containerengine_cluster.hospital_oke.id
  compartment_id     = local.effective_compartment_ocid
  kubernetes_version = local.k8s_version
  name               = "${var.cluster_name}-pool"
  node_shape         = var.node_shape

  node_shape_config {
    ocpus         = var.node_ocpus
    memory_in_gbs = var.node_memory_gb
  }

  node_source_details {
    image_id                = local.resolved_node_image_id
    source_type             = "IMAGE"
    boot_volume_size_in_gbs = var.node_boot_volume_gb
  }

  node_config_details {
    size = var.node_pool_size

    placement_configs {
      availability_domain = data.oci_identity_availability_domains.ads.availability_domains[0].name
      subnet_id           = oci_core_subnet.oke_node_subnet.id
    }
  }

  ssh_public_key = var.ssh_public_key_path != "" ? file(pathexpand(var.ssh_public_key_path)) : null

  lifecycle {
    ignore_changes = [node_source_details[0].image_id]
  }
}
