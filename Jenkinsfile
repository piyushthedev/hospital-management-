
pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '10'))
    }

    triggers {
        pollSCM('H/5 * * * *')
    }

    parameters {
        booleanParam(
            name: 'RUN_SONARQUBE',
            defaultValue: true,
            description: 'Run SonarQube code quality and JaCoCo coverage analysis'
        )
        booleanParam(
            name: 'RUN_TRIVY',
            defaultValue: true,
            description: 'Run Trivy security scan for vulnerabilities, IaC misconfigurations, and secrets'
        )
        string(
            name: 'SONAR_HOST_URL',
            defaultValue: 'http://127.0.0.1:9000/sonar',
            description: 'SonarQube server base URL'
        )
        booleanParam(
            name: 'DEPLOY_WITH_TERRAFORM',
            defaultValue: false,
            description: 'Run Terraform plan and apply after all tests and builds succeed'
        )
        booleanParam(
            name: 'CREATE_OCI_INFRA',
            defaultValue: false,
            description: 'Provision/reconcile OCI VCN & VM resources (false = app-only deploy to DEPLOY_HOST)'
        )
        string(
            name: 'DEPLOY_HOST',
            defaultValue: '129.225.67.7',
            description: 'Target Oracle Cloud instance public IP for Terraform app deployment'
        )
        string(
            name: 'GIT_BRANCH',
            defaultValue: 'main',
            description: 'Git branch for Terraform remote deployment'
        )
    }

    stages {

        stage('Check Environment') {
            steps {
                echo 'Checking Java, Node.js, Terraform, and Trivy versions'

                sh '''
                    java -version
                    node --version
                    npm --version
                    if command -v terraform >/dev/null 2>&1; then
                        terraform version
                    else
                        echo "terraform CLI not installed on this agent (skipping apply unless provided)"
                    fi
                    if command -v trivy >/dev/null 2>&1; then
                        trivy --version
                    else
                        echo "trivy CLI not installed on this agent"
                    fi
                '''
            }
        }

        stage('Node.js Tests') {
            steps {
                echo 'Running Hospital Management Node.js tests'

                sh 'npm test'
            }
        }

        stage('Spring Boot Build and Tests') {
            steps {
                echo 'Building Spring Boot application'

                dir('backend') {
                    sh '''
                        chmod +x mvnw
                        ./mvnw -B clean verify
                    '''
                }
            }
        }

        stage('SonarQube Analysis') {
            when {
                expression { return params.RUN_SONARQUBE != false }
            }
            steps {
                echo "Running SonarQube analysis against ${params.SONAR_HOST_URL ?: 'http://127.0.0.1:9000/sonar'}"

                dir('backend') {
                    sh '''
                        set -eu
                        SONAR_URL="${SONAR_HOST_URL:-http://127.0.0.1:9000/sonar}"
                        if ! curl -fsS "${SONAR_URL}/api/system/status" >/dev/null 2>&1; then
                            echo "SonarQube server not reachable at ${SONAR_URL}; skipping scan."
                            exit 0
                        fi
                        TOKEN_ARG=""
                        if [ -n "${SONAR_TOKEN:-}" ]; then
                            TOKEN_ARG="-Dsonar.login=${SONAR_TOKEN}"
                        fi
                        ./mvnw -B sonar:sonar \
                            -Dsonar.projectKey=hospital-management-system \
                            -Dsonar.projectName="Hospital Management System" \
                            -Dsonar.host.url="${SONAR_URL}" \
                            ${TOKEN_ARG}
                    '''
                }
            }
        }

        stage('Terraform Validate') {
            steps {
                echo 'Validating Terraform infrastructure definitions'

                dir('terraform') {
                    sh '''
                        if ! command -v terraform >/dev/null 2>&1; then
                            echo "terraform CLI not found on agent; skipping validate stage"
                            exit 0
                        fi
                        terraform fmt -check -recursive
                        for dir in app oci oke; do
                            echo "Validating terraform/${dir}..."
                            (
                                cd "$dir"
                                terraform init -backend=false -input=false
                                terraform validate
                            )
                        done
                    '''
                }
            }
        }

        stage('Trivy Security Scan') {
            when {
                expression { return params.RUN_TRIVY != false }
            }
            steps {
                echo 'Running Trivy vulnerability, IaC misconfiguration, and secret scan'

                sh '''
                    set -eu
                    if ! command -v trivy >/dev/null 2>&1; then
                        echo "trivy CLI not found on agent; skipping scan"
                        exit 0
                    fi
                    trivy fs --scanners vuln,misconfig,secret --severity HIGH,CRITICAL --format json --output trivy-report.json .
                    trivy fs --scanners vuln,misconfig,secret --severity HIGH,CRITICAL --exit-code 1 .
                '''
            }
        }

        stage('Archive Build') {
            steps {
                echo 'Archiving Spring Boot JAR and security reports'

                archiveArtifacts(
                    artifacts: 'backend/target/*.jar, trivy-report.json',
                    allowEmptyArchive: true,
                    fingerprint: true
                )
            }
        }

        stage('Terraform Plan & Deploy') {
            when {
                expression { return params.DEPLOY_WITH_TERRAFORM }
            }
            steps {
                echo "Deploying Hospital Management System via Terraform (CREATE_OCI_INFRA=${params.CREATE_OCI_INFRA})"

                withCredentials([
                    file(credentialsId: 'oci-ssh-private-key', variable: 'OCI_SSH_KEY'),
                    string(credentialsId: 'hms-db-password', variable: 'TF_VAR_db_password'),
                    string(credentialsId: 'hms-jwt-secret', variable: 'TF_VAR_jwt_secret')
                ]) {
                    sh '''
                        set -eu
                        TF_DIR="terraform/app"
                        if [ "${CREATE_OCI_INFRA:-false}" = "true" ]; then
                            TF_DIR="terraform/oci"
                        fi

                        export TF_VAR_deploy_host="${DEPLOY_HOST:-129.225.67.7}"
                        RAW_BRANCH="${GIT_BRANCH:-main}"
                        export TF_VAR_git_branch="${RAW_BRANCH#origin/}"
                        export TF_VAR_deploy_revision="${GIT_COMMIT:-manual}"
                        export TF_VAR_ssh_private_key_path="${OCI_SSH_KEY}"

                        cd "${TF_DIR}"
                        terraform init -input=false
                        terraform plan -input=false -out=tfplan
                        terraform apply -input=false -auto-approve tfplan
                    '''
                }
            }
        }
    }

    post {
        success {
            echo 'Hospital Management CI/CD Pipeline completed successfully!'
        }

        failure {
            echo 'Pipeline failed. Please check the Jenkins console output.'
        }
    }
}
