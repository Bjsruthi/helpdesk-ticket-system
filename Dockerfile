# syntax=docker/dockerfile:1
FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /workspace
RUN apk add --no-cache wget unzip
COPY .mvn .mvn
COPY --chmod=755 mvnw pom.xml ./
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 \
    sed -i 's/\r$//' mvnw && MAVEN_OPTS="-Xmx384m" ./mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S helpdesk && adduser -S -G helpdesk helpdesk
COPY --from=build /workspace/target/helpdesk-*.jar app.jar
USER helpdesk
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
