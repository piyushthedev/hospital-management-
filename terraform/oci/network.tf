locals {
  effective_compartment_ocid = var.compartment_ocid != "" ? var.compartment_ocid : var.tenancy_ocid
  create_network             = var.existing_subnet_ocid == ""
}

resource "oci_core_vcn" "hospital_vcn" {
  count          = local.create_network ? 1 : 0
  compartment_id = local.effective_compartment_ocid
  cidr_block     = var.vcn_cidr
  display_name   = "hospital-management-vcn"
  dns_label      = "hospitalvcn"
}

resource "oci_core_internet_gateway" "hospital_igw" {
  count          = local.create_network ? 1 : 0
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.hospital_vcn[0].id
  display_name   = "hospital-management-igw"
  enabled        = true
}

resource "oci_core_default_route_table" "hospital_rt" {
  count                      = local.create_network ? 1 : 0
  manage_default_resource_id = oci_core_vcn.hospital_vcn[0].default_route_table_id
  display_name               = "hospital-management-default-rt"

  route_rules {
    destination       = "0.0.0.0/0"
    destination_type  = "CIDR_BLOCK"
    network_entity_id = oci_core_internet_gateway.hospital_igw[0].id
  }
}

resource "oci_core_security_list" "hospital_sec_list" {
  count          = local.create_network ? 1 : 0
  compartment_id = local.effective_compartment_ocid
  vcn_id         = oci_core_vcn.hospital_vcn[0].id
  display_name   = "hospital-management-sec-list"

  egress_security_rules {
    protocol    = "all"
    destination = "0.0.0.0/0"
  }

  ingress_security_rules {
    protocol    = "6"
    source      = var.allowed_ssh_cidr
    description = "SSH access"
    tcp_options {
      min = 22
      max = 22
    }
  }

  ingress_security_rules {
    protocol    = "6"
    source      = "0.0.0.0/0"
    description = "HTTP traffic"
    tcp_options {
      min = 80
      max = 80
    }
  }

  ingress_security_rules {
    protocol    = "6"
    source      = "0.0.0.0/0"
    description = "HTTPS traffic"
    tcp_options {
      min = 443
      max = 443
    }
  }
}

resource "oci_core_subnet" "hospital_subnet" {
  count             = local.create_network ? 1 : 0
  compartment_id    = local.effective_compartment_ocid
  vcn_id            = oci_core_vcn.hospital_vcn[0].id
  cidr_block        = var.subnet_cidr
  display_name      = "hospital-management-public-subnet"
  dns_label         = "hospitalsubnet"
  security_list_ids = [oci_core_security_list.hospital_sec_list[0].id]
}
