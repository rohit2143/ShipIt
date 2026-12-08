FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build

COPY pom.xml .
COPY .mvn/ .mvn/
COPY mvnw mvnw.cmd* ./
RUN mvn dependency:go-offline -B || true

COPY src ./src
RUN mvn clean package -DskipTests -B

FROM eclipse-temurin:21-jre-alpine AS runner
WORKDIR /app

# git & docker-cli are required by ShipIt's build/container orchestration worker
RUN apk add --no-cache git docker-cli curl

RUN mkdir -p /tmp/shipit-builds /tmp/shipit-nginx /app/secrets

COPY --from=builder /build/target/*.jar /app/app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
  CMD curl -fsS http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
