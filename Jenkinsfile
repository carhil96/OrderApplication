pipeline {
  agent { label 'orderapp-build' }

  options {
    timestamps()
  }

  environment {
    SPRING_DATASOURCE_URL = 'jdbc:postgresql://postgres-ci:5432/appdb'
    SPRING_DATASOURCE_USERNAME = 'app'
    SPRING_DATASOURCE_PASSWORD = 'ci_test_password_only'
    SPRING_CLICKHOUSE_URL='jdbc:clickhouse://localhost:8123/default'
    SPRING_KAFKA_BOOTSTRAP_SERVERS='localhost:29092'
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

    stage('Build Docker image') {
      steps {
        sh 'docker build --pull --tag orderapplication:${GIT_COMMIT} .'
      }
    }
  }
}
