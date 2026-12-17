pipeline {
  agent { label 'orderapp-build' }

  options {
    timestamps()
    disableConcurrentBuilds()
  }

  environment {
    SPRING_DATASOURCE_URL = 'jdbc:postgresql://postgres-ci:5432/appdb'
    SPRING_DATASOURCE_USERNAME = 'app'
    SPRING_DATASOURCE_PASSWORD = 'ci_test_password_only'
    SPRING_CLICKHOUSE_URL = 'jdbc:clickhouse://localhost:8123/default'
    SPRING_KAFKA_BOOTSTRAP_SERVERS = 'localhost:29092'

    AWS_REGION = 'eu-north-1'
    AWS_ACCOUNT_ID = '862514177233'
    ECR_REGISTRY = '862514177233.dkr.ecr.eu-north-1.amazonaws.com'
    ECR_REPOSITORY = 'order-application'
    ECS_CLUSTER = 'orderapplication-lab'
    ECS_TASK_FAMILY = 'orderapplication-api'
    ECS_CONTAINER_NAME = 'order-application'

    JAVA_HOME = '/usr/lib/jvm/java-21-amazon-corretto.x86_64'
    PATH_JDK21 = '/usr/lib/jvm/java-21-amazon-corretto.x86_64/bin'
  }

  parameters {
    string(name: 'ECS_SERVICE_NAME', defaultValue: 'orderapplication-api-service', description: 'Servicio ECS Fargate que se actualizará en orderapplication-lab.')
  }

  stages {
    stage('Build and test') {
      steps {
        sh 'mvn -B clean verify'
      }
      post {
        always {
          junit testResults: 'target/surefire-reports/*.xml', allowEmptyResults: true
        }
      }
    }

    stage('Check deployment tools and AWS identity') {
      steps {
        sh '''
          set -eu
          if [ -z "${ECS_SERVICE_NAME:-}" ]; then
            echo 'ECS_SERVICE_NAME is required; create the permanent ECS service before running a deployment.' >&2
            exit 1
          fi
          command -v aws
          command -v docker
          command -v jq
          aws --version
          docker buildx version
          docker buildx inspect --bootstrap
          ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
          if [ "$ACCOUNT_ID" != "$AWS_ACCOUNT_ID" ]; then
            echo "AWS identity account mismatch: expected $AWS_ACCOUNT_ID, got $ACCOUNT_ID" >&2
            exit 1
          fi

          SERVICE_STATUS=$(aws ecs describe-services \
            --cluster "$ECS_CLUSTER" \
            --services "$ECS_SERVICE_NAME" \
            --region "$AWS_REGION" \
            --query 'services[0].status' \
            --output text)
          if [ "$SERVICE_STATUS" != 'ACTIVE' ]; then
            echo "ECS service $ECS_SERVICE_NAME is not ACTIVE (status: $SERVICE_STATUS)" >&2
            exit 1
          fi
        '''
      }
    }

    stage('Build and push ARM64 image to ECR') {
      steps {
        script {
          env.IMAGE_TAG = sh(script: 'git rev-parse --short=12 HEAD', returnStdout: true).trim()
          env.IMAGE_URI = "${env.ECR_REGISTRY}/${env.ECR_REPOSITORY}:${env.IMAGE_TAG}"
        }
        sh '''
          set -eu
          aws ecr get-login-password --region "$AWS_REGION" \
            | docker login --username AWS --password-stdin "$ECR_REGISTRY"
          docker buildx build \
            --platform linux/arm64 \
            --pull \
            --file Dockerfile.ci \
            --tag "$IMAGE_URI" \
            --push \
            .
        '''
      }
    }

    stage('Approve ECS deployment') {
      steps {
        script {
          input message: "¿Desplegar ${env.IMAGE_URI} en ${env.ECS_CLUSTER}/${params.ECS_SERVICE_NAME}?", ok: 'Desplegar'
        }
      }
    }

    stage('Register task definition and deploy to ECS') {
      steps {
        sh '''
          set -eu
          umask 077
          WORK_DIR=$(mktemp -d)
          trap 'rm -rf "$WORK_DIR"' EXIT

          aws ecs describe-task-definition \
            --task-definition "$ECS_TASK_FAMILY" \
            --region "$AWS_REGION" \
            --query taskDefinition > "$WORK_DIR/task-definition.json"

          jq --arg image "$IMAGE_URI" --arg container "$ECS_CONTAINER_NAME" '
            del(.taskDefinitionArn, .revision, .status, .requiresAttributes,
                .compatibilities, .registeredAt, .registeredBy)
            | .containerDefinitions |= map(
                if .name == $container then .image = $image else . end
              )
          ' "$WORK_DIR/task-definition.json" > "$WORK_DIR/task-definition-register.json"

          if ! jq -e --arg container "$ECS_CONTAINER_NAME" \
            '.containerDefinitions | any(.name == $container)' \
            "$WORK_DIR/task-definition-register.json" >/dev/null; then
            echo "Container $ECS_CONTAINER_NAME not found in task family $ECS_TASK_FAMILY" >&2
            exit 1
          fi

          TASK_DEFINITION_ARN=$(aws ecs register-task-definition \
            --cli-input-json "file://$WORK_DIR/task-definition-register.json" \
            --region "$AWS_REGION" \
            --query 'taskDefinition.taskDefinitionArn' \
            --output text)

          aws ecs update-service \
            --cluster "$ECS_CLUSTER" \
            --service "$ECS_SERVICE_NAME" \
            --task-definition "$TASK_DEFINITION_ARN" \
            --region "$AWS_REGION" >/dev/null

          aws ecs wait services-stable \
            --cluster "$ECS_CLUSTER" \
            --services "$ECS_SERVICE_NAME" \
            --region "$AWS_REGION"

          ACTIVE_TASK_DEFINITION_ARN=$(aws ecs describe-services \
            --cluster "$ECS_CLUSTER" \
            --services "$ECS_SERVICE_NAME" \
            --region "$AWS_REGION" \
            --query 'services[0].taskDefinition' \
            --output text)

          if [ "$ACTIVE_TASK_DEFINITION_ARN" != "$TASK_DEFINITION_ARN" ]; then
            echo "ECS stabilized on $ACTIVE_TASK_DEFINITION_ARN instead of $TASK_DEFINITION_ARN; deployment was rolled back or superseded." >&2
            exit 1
          fi

          echo "Deployment completed: $TASK_DEFINITION_ARN ($IMAGE_URI)"
        '''
      }
    }
  }
}
