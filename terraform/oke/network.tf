locals {
  effective_compartment_ocid = var.compartment_ocid != "" ? var.compartment_ocid : var.tenancy_ocid
}

data "oci_core_services" "all_oci_services" {
  filter {
    name   = "name"
    values = ["All .* Services In Oracle Services Network"]
    regex  = true
  }
}

resource "oci_core_vcn" "oke_vcn" {
  compartment_id = local.effective_compartment_ocid
  cidr_block     = var.vcn_cidr
  display_name   = "${var.cluster_name}-vcn"
  dns_label      = "hospitaloke"
}

resource "oci_core_internet_gateway" "oke_igw" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-igw"
  enabled        = true
}

resource "oci_core_nat_gateway" "oke_nat" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-nat"
}

resource "oci_core_service_gateway" "oke_sgw" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-sgw"

  services {
    service_id = data.oci_core_services.all_oci_services.services[0].id
  }
}

resource "oci_core_route_table" "oke_public_rt" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-public-rt"

  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_internet_gateway.oke_igw.id
  }
}

resource "oci_core_route_table" "oke_private_rt" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-private-rt"

  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_nat_gateway.oke_nat.id
  }

  route_rules {
    destination       = data.oci_core_services.all_oci_services.services[0].cidr_block
    destination_type  = "SERVICE_CIDR_BLOCK"
    network_entity_id = oci_core_service_gateway.oke_sgw.id
  }
}

resource "oci_core_security_list" "oke_api_seclist" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-api-seclist"

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  ingress_security_rules {
    protocol    = "6"
    source      = "0.0.0.0/0"
    description = "Kubernetes API endpoint"
    tcp_options {
      min = 6443
      max = 6443
    }
  }

  ingress_security_rules {
    protocol    = "6"
    source      = var.vcn_cidr
    description = "OKE worker-to-control-plane communication"
    tcp_options {
      min = 12250
      max = 12250
    }
  }
}

resource "oci_core_security_list" "oke_lb_seclist" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-lb-seclist"

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  ingress_security_rules {
    protocol    = "6"
    source      = "0.0.0.0/0"
    description = "HTTP LoadBalancer"
    tcp_options {
      min = 80
      max = 80
    }
  }

  ingress_security_rules {
    protocol    = "6"
    source      = "0.0.0.0/0"
    description = "HTTPS LoadBalancer"
    tcp_options {
      min = 443
      max = 443
    }
  }
}

resource "oci_core_security_list" "oke_node_seclist" {
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.oke_vcn.id
  display_name   = "${var.cluster_name}-node-seclist"

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  ingress_security_rules {
    protocol    = "all"
    source      = var.vcn_cidr
    description = "All intra-VCN cluster traffic"
  }

  ingress_security_rules {
    protocol    = "1"
    source      = "0.0.0.0/0"
    description = "Path MTU discovery"
    icmp_options {
      type = 3
      code = 4
    }
  }
}

resource "oci_core_subnet" "oke_api_subnet" {
  compartment_id             = local.effective_compartment_ocid
  vcn_id                     = oci_core_vcn.oke_vcn.id
  cidr_block                 = cidrsubnet(var.vcn_cidr, 12, 0)
  display_name               = "${var.cluster_name}-api-subnet"
  dns_label                  = "okeapi"
  prohibit_public_ip_on_vnic = false
  route_table_id             = oci_core_route_table.oke_public_rt.id
  security_list_ids          = [oci_core_security_list.oke_api_seclist.id]
}

resource "oci_core_subnet" "oke_lb_subnet" {
  compartment_id             = local.effective_compartment_ocid
  vcn_id                     = oci_core_vcn.oke_vcn.id
  cidr_block                 = cidrsubnet(var.vcn_cidr, 8, 1)
  display_name               = "${var.cluster_name}-lb-subnet"
  dns_label                  = "okelb"
  prohibit_public_ip_on_vnic = false
  route_table_id             = oci_core_route_table.oke_public_rt.id
  security_list_ids          = [oci_core_security_list.oke_lb_seclist.id]
}

resource "oci_core_subnet" "oke_node_subnet" {
  compartment_id             = local.effective_compartment_ocid
  vcn_id                     = oci_core_vcn.oke_vcn.id
  cidr_block                 = cidrsubnet(var.vcn_cidr, 8, 10)
  display_name               = "${var.cluster_name}-node-subnet"
  dns_label                  = "okenode"
  prohibit_public_ip_on_vnic = true
  route_table_id             = oci_core_route_table.oke_private_rt.id
  security_list_ids          = [oci_core_security_list.oke_node_seclist.id]
}
