# Hospital Management System — Oracle OKE Kubernetes Deployment

## Manifests
- `namespace.yaml`: `hospital-management` namespace
- `configmap.yaml`: Non-secret runtime configuration (`SPRING_DATASOURCE_URL`, `BACKEND_URL`, OTP flags)
- `secret.example.yaml`: Template for `hospital-secrets` (`DB_PASSWORD`, `JWT_SECRET`, SMTP/SMS credentials)
- `postgres.yaml`: PostgreSQL 16 `StatefulSet` + 20Gi `PersistentVolumeClaim` (`oci-bv` on OKE) + headless `Service`
- `backend.yaml`: Spring Boot `Deployment` (2 replicas, `/api/health` probes) + `ClusterIP` `Service`
- `frontend.yaml`: Node.js 22 `Deployment` (2 replicas, `/frontend-health` probes) + OCI Flexible `LoadBalancer` `Service` (port `80`)
- `hpa.yaml`: CPU autoscaling (`2` to `6` pods) for backend & frontend

## Build & Push Images to Oracle Container Registry (OCIR — Hyderabad `hyd.ocir.io`)
```bash
# 1. Authenticate Docker to OCIR
docker login hyd.ocir.io -u '<tenancy-namespace>/<oci-username>'

# 2. Build & push backend and frontend images
docker build -t hyd.ocir.io/<tenancy-namespace>/hospital-backend:latest ./backend
docker build -t hyd.ocir.io/<tenancy-namespace>/hospital-frontend:latest .
docker push hyd.ocir.io/<tenancy-namespace>/hospital-backend:latest
docker push hyd.ocir.io/<tenancy-namespace>/hospital-frontend:latest
```

## Deploy to OKE Cluster
```bash
# 1. Configure kubeconfig from OCI (replace CLUSTER_OCID)
oci ce cluster create-kubeconfig \
  --cluster-id <CLUSTER_OCID> \
  --file ~/.kube/config \
  --region ap-hyderabad-1 \
  --token-version 2.0.0

# 2. Create namespace and secrets (never commit k8s/secret.yaml)
kubectl apply -f k8s/namespace.yaml
cp k8s/secret.example.yaml k8s/secret.yaml
# Edit k8s/secret.yaml, then apply:
kubectl apply -f k8s/secret.yaml

# 3. Deploy all Kubernetes resources and bind your OCIR images
kubectl apply -k k8s/
kubectl -n hospital-management set image deployment/hospital-backend hospital-backend=hyd.ocir.io/<tenancy-namespace>/hospital-backend:latest
kubectl -n hospital-management set image deployment/hospital-frontend hospital-frontend=hyd.ocir.io/<tenancy-namespace>/hospital-frontend:latest

# 4. Get the OCI Load Balancer External IP
kubectl -n hospital-management get svc hospital-frontend -w
```
