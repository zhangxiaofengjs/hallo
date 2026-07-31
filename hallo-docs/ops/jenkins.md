```json
pipeline {
    agent any

    // 定义环境变量，方便后续修改路径
    environment {
        // 代码目录
        WS_DIR = 'd:/WEB-site/commonprogs/jenkins_workspace/hallo'
    }
    tools {
        // 这里的名称必须与全局工具配置中填写的完全一致
        maven 'Maven-3.9.10'
    }
    stages {
        // 第一步：统一拉取代码
        stage('拉取代码') {
            steps {
                dir("${WS_DIR}/src") {
                    git branch: 'main',
                    url: 'http://172.24.1.225:8099/git/root/hallo.git',
                    credentialsId: '52124385-2e2d-4486-8f0d-f8c8a4c6785d'
                }
            }
        }

        // 第二步：编译前端
        stage('构建前端') {
            steps {
                dir("${WS_DIR}/src/hallo-fe") {
                    bat 'npm install'
                    bat 'npm run build'
                }
            }
        }

        // 第三步：编译后端
        stage('构建后端') {
            steps {
                dir("${WS_DIR}/src/hallo-be") {
                    bat 'mvn clean package -DskipTests -o -s d:/WEB-site/commonprogs/jenkins_workspace/mavenrepo/settings.xml'
                }
            }
        }

        // 第四步：统一本地部署
        stage('本地部署') {
            steps {
                // 调用统一的部署脚本
                dir("${WS_DIR}") {
                    bat './deploy.bat'
                }
            }
        }
    }
}
```
