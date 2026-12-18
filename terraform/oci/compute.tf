data "oci_identity_availability_domains" "ads" {
  compartment_id = var.tenancy_ocid
}

data "oci_core_images" "ubuntu" {
  compartment_id           = local.effective_compartment_ocid
  operating_system         = "Canonical Ubuntu"
  operating_system_version = var.ubuntu_version
  shape                    = var.instance_shape
  sort_by                  = "TIMECREATED"
  sort_order               = "DESC"
}

locals {
  resolved_ad        = var.availability_domain != "" ? var.availability_domain : data.oci_identity_availability_domains.ads.availability_domains[0].name
  resolved_subnet_id = var.existing_subnet_ocid != "" ? var.existing_subnet_ocid : oci_core_subnet.hospital_subnet[0].id

  cloud_init_rendered = templatefile("${path.module}/templates/cloud-init.sh.tftpl", {
    git_repo_url             = var.git_repo_url
    git_branch               = var.git_branch
    db_name                  = var.db_name
    db_user                  = var.db_user
    db_password              = var.db_password
    jwt_secret               = var.jwt_secret
    otp_expose_code          = var.otp_expose_code ? "true" : "false"
    otp_require_live         = var.otp_require_live_delivery ? "true" : "false"
    otp_default_country_code = var.otp_default_country_code
    smtp_host                = var.smtp_host
    smtp_port                = var.smtp_port
    smtp_user                = var.smtp_user
    smtp_pass                = var.smtp_pass
    smtp_from                = var.smtp_from
    twilio_account_sid       = var.twilio_account_sid
    twilio_auth_token        = var.twilio_auth_token
    twilio_from_number       = var.twilio_from_number
    fast2sms_api_key         = var.fast2sms_api_key
  })
}

resource "oci_core_instance" "hospital_vm" {
  availability_domain = local.resolved_ad
  compartment_id      = local.effective_compartment_ocid
  display_name        = var.instance_display_name
  shape               = var.instance_shape

  shape_config {
    ocpus         = var.instance_ocpus
    memory_in_gbs = var.instance_memory_gb
  }

  create_vnic_details {
    subnet_id        = local.resolved_subnet_id
    assign_public_ip = true
    display_name     = "${var.instance_display_name}-vnic"
  }

  source_details {
    source_type             = "image"
    source_id               = data.oci_core_images.ubuntu.images[0].id
    boot_volume_size_in_gbs = var.boot_volume_size_gb
  }

  metadata = {
    ssh_authorized_keys = file(pathexpand(var.ssh_public_key_path))
    user_data           = base64encode(local.cloud_init_rendered)
  }

  lifecycle {
    ignore_changes = [
      source_details[0].source_id,
      metadata["user_data"],
    ]
  }
}
