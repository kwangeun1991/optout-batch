# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.gradle \
    sh ./gradlew --no-daemon bootJar -x test \
    && cp build/libs/*.jar /app.jar

FROM eclipse-temurin:25-jre
# 컨테이너 안에서도 root 로 실행하지 않는다.
RUN groupadd --system app && useradd --system --gid app --no-create-home app
USER app
WORKDIR /app
COPY --from=build /app.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Duser.timezone=Asia/Seoul"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
