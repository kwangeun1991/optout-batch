# 로컬에 JDK 21 이 없을 때 Docker 컨테이너 안에서 Gradle 을 실행한다.
# 사용 예: ./scripts/gradle-docker.ps1 build
#          ./scripts/gradle-docker.ps1 :smartfinder-api:test
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$GradleArgs)

$root = Split-Path -Parent $PSScriptRoot
docker run --rm `
    -v "${root}:/workspace" `
    -v edu-platform-gradle-cache:/root/.gradle `
    -w /workspace `
    eclipse-temurin:21-jdk `
    sh ./gradlew --no-daemon @GradleArgs
exit $LASTEXITCODE
