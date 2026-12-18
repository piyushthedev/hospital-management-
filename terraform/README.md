# Hospital Management System — Terraform Automation

This directory provides modular Terraform automation for **Oracle Cloud Infrastructure (OCI)** and full-stack Hospital Management deployment (`Spring Boot 8080 + PostgreSQL + Node.js 22 + Nginx`).

## Structure
- `modules/app_deploy/`: Reusable Terraform module that writes `/etc/hospital-management.env`, updates code from Git, builds the Spring Boot JAR, configures Nginx, restarts systemd units, and verifies `/api/health`.
- `app/`: Lightweight deployment root module targeting an existing Ubuntu VM (such as `129.225.67.7`) over SSH — requires **no OCI API keys**.
- `oci/`: Full OCI Infrastructure-as-Code root module that provisions VCN, Internet Gateway, Route Table, Security List (`22`, `80`, `443`), Subnet, `VM.Standard.E5.Flex` Ubuntu instance + `cloud-init`, and invokes `modules/app_deploy`.
- `oke/`: Oracle Container Engine for Kubernetes (OKE) Terraform root module that provisions an isolated VCN (public API/LoadBalancer subnets + NAT/Service-gateway private worker subnet), OKE `ENHANCED_CLUSTER`, `VM.Standard.E5.Flex` worker node pool, and `kubeconfig` instructions for [k8s/](../k8s/README.md).

---

## 1. Automated Deployment to Your Existing Oracle Server (`129.225.67.7`)
```bash
cd terraform/app
cp terraform.tfvars.example terraform.tfvars
# Edit db_password, jwt_secret, ssh_private_key_path (and optional SMTP/SMS keys)
terraform init
terraform plan
terraform apply
```

## 2. Full Oracle Cloud Infrastructure Provisioning from Scratch (`ap-hyderabad-1`)
```bash
cd terraform/oci
cp terraform.tfvars.example terraform.tfvars
# Fill OCI tenancy/user/fingerprint/private_key_path and app secrets
terraform init
terraform plan
terraform apply
```

### Importing Your Existing OCI VM & VCN (Optional)
```bash
cd terraform/oci
terraform import 'oci_core_vcn.hospital_vcn[0]' ocid1.vcn.oc1.ap-hyderabad-1.amaaaaaav6mmxcqa7jiwh5i5g5ao2n7hlwpbc5vzo5tptfh7xx4aijg2r7xa
terraform import oci_core_instance.hospital_vm ocid1.instance.oc1.ap-hyderabad-1.anuhsljrv6mmxcqcvfr74ntd65wunieb4pnaqq233g62p46tit3qzdzegnla
```

## 3. Automated Jenkins CI/CD Pipeline
[Jenkinsfile](../Jenkinsfile) runs `terraform fmt -check -recursive`, `terraform init -backend=false`, and `terraform validate` across `terraform/app` and `terraform/oci` on builds when `terraform` is installed, and deploys automatically when `DEPLOY_WITH_TERRAFORM=true`.
