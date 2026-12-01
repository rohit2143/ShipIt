package com.shipit.backend.build.generator;

import com.shipit.backend.build.exception.BuildException;
import com.shipit.backend.build.logging.BuildLogBuffer;
import com.shipit.backend.build.logging.LogSource;
import com.shipit.backend.build.model.BuildPlan;
import com.shipit.backend.build.model.ProjectType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Synthesizes minimal, hardened, multi-stage Dockerfiles for detected applications
 * that do not provide their own custom Dockerfile.
 */
@Slf4j
@Component
public class DockerfileGenerator {

    private static final String DEFAULT_MAVEN_BUILDER_IMAGE = "maven:3.9.9-eclipse-temurin-21-alpine";

    /**
     * Generates a Dockerfile if necessary, writing it into the application root directory.
     *
     * @param appRoot Application root directory inside the workspace.
     * @param buildPlan Discovered build coordinates and metadata.
     * @param logBuffer Buffer for recording generation events.
     * @return Path to the Dockerfile to be used for container image building.
     */
    public Path generateDockerfile(Path appRoot, BuildPlan buildPlan, BuildLogBuffer logBuffer) {
        if (appRoot == null || !Files.exists(appRoot)) {
            throw new IllegalArgumentException("Application root directory must exist: " + appRoot);
        }
        if (buildPlan == null) {
            throw new IllegalArgumentException("BuildPlan must not be null");
        }

        // Custom Dockerfile already provided
        if (buildPlan.isCustomDockerfile() || buildPlan.getProjectType() == ProjectType.DOCKERFILE_CUSTOM) {
            Path customPath = Path.of(buildPlan.getDockerfilePath());
            if (!Files.exists(customPath)) {
                throw new BuildException("Referenced custom Dockerfile not found at: " + customPath, "DOCKERFILE_NOT_FOUND");
            }
            log.info("Using repository's custom Dockerfile at: {}", customPath);
            if (logBuffer != null) {
                logBuffer.append(LogSource.SYSTEM, "Using repository's custom Dockerfile.");
            }
            return customPath;
        }

        // Generate for Maven Spring Boot
        if (buildPlan.getProjectType() == ProjectType.MAVEN_SPRING_BOOT) {
            return writeGeneratedDockerfile(
                    appRoot,
                    buildPlan,
                    synthesizeMavenDockerfile(buildPlan),
                    "Generated multi-stage Dockerfile for Maven Spring Boot application.",
                    logBuffer
            );
        }

        // Generate for Node.js / Express / MERN backend
        if (buildPlan.getProjectType() == ProjectType.NODE_EXPRESS) {
            return writeGeneratedDockerfile(
                    appRoot,
                    buildPlan,
                    synthesizeNodeExpressDockerfile(buildPlan),
                    "Generated hardened Dockerfile for Node.js / Express application.",
                    logBuffer
            );
        }

        // Generate for React / Vite static SPA
        if (buildPlan.getProjectType() == ProjectType.NODE_STATIC_SPA) {
            return writeGeneratedDockerfile(
                    appRoot,
                    buildPlan,
                    synthesizeNodeStaticSpaDockerfile(buildPlan),
                    "Generated multi-stage Nginx Dockerfile for React/Vite SPA.",
                    logBuffer
            );
        }

        throw new BuildException("Cannot generate Dockerfile for project type: " + buildPlan.getProjectType(), "UNSUPPORTED_PROJECT_TYPE");
    }

    private Path writeGeneratedDockerfile(
            Path appRoot,
            BuildPlan buildPlan,
            String dockerfileContent,
            String logMessage,
            BuildLogBuffer logBuffer
    ) {
        Path targetDockerfile = appRoot.resolve("Dockerfile.shipit");
        try {
            Files.writeString(targetDockerfile, dockerfileContent, StandardCharsets.UTF_8);
            log.info("Generated Dockerfile for deployment {} ({}) at {}",
                    buildPlan.getDeploymentId(), buildPlan.getProjectType(), targetDockerfile);
            if (logBuffer != null) {
                logBuffer.append(LogSource.SYSTEM, logMessage);
            }
            buildPlan.setDockerfilePath(targetDockerfile.toAbsolutePath().toString());
            return targetDockerfile;
        } catch (IOException e) {
            log.error("Failed to write generated Dockerfile at: {}", targetDockerfile, e);
            throw new BuildException("Failed to generate Dockerfile: " + e.getMessage(), "DOCKERFILE_GENERATION_FAILED");
        }
    }

    /**
     * Synthesizes a hardened multi-stage Dockerfile for Java / Spring Boot.
     */
    public String synthesizeMavenDockerfile(BuildPlan buildPlan) {
        String builderImage = DEFAULT_MAVEN_BUILDER_IMAGE;
        String runnerImage = (buildPlan.getJreImage() != null && !buildPlan.getJreImage().isBlank())
                ? buildPlan.getJreImage()
                : "eclipse-temurin:21-jre-alpine";

        String compileCommand = (buildPlan.getBuildCommand() != null && !buildPlan.getBuildCommand().isBlank())
                ? buildPlan.getBuildCommand()
                : "mvn clean package -DskipTests -B";

        int port = buildPlan.getPort() > 0 ? buildPlan.getPort() : 8080;

        return String.format("""
                # --- Multi-Stage Build generated by ShipIt Build Engine ---
                # Stage 1: Build stage
                FROM %s AS builder
                WORKDIR /build

                # Copy build descriptors first for dependency layer caching
                COPY pom.xml .
                COPY .mvn/ .mvn/
                COPY mvnw mvnw.cmd* ./

                # Pre-download dependencies (optional cache step)
                RUN mvn dependency:go-offline -B || true

                # Copy remaining application source code
                COPY . .

                # Compile and package the application
                RUN %s

                # Stage 2: Minimal hardened runtime stage
                FROM %s AS runner
                WORKDIR /app

                # Run as dedicated unprivileged user for security
                RUN addgroup -g 10001 -S shipitgroup && \\
                    adduser -u 10001 -S shipituser -G shipitgroup

                # Copy packaged jar artifact from builder stage
                COPY --from=builder /build/target/*.jar /app/app.jar

                # Enforce non-root ownership
                RUN chown -R shipituser:shipitgroup /app

                USER shipituser

                EXPOSE %d

                ENTRYPOINT ["java", "-jar", "/app/app.jar"]
                """,
                builderImage,
                compileCommand,
                runnerImage,
                port
        );
    }

    /**
     * Synthesizes a hardened Dockerfile for Node.js / Express / MERN backend servers.
     */
    public String synthesizeNodeExpressDockerfile(BuildPlan buildPlan) {
        String pm = resolvePackageManager(buildPlan);
        String installCmd = buildNodeInstallCommand(pm);
        int port = buildPlan.getPort() > 0 ? buildPlan.getPort() : 8080;
        String startCommand = (buildPlan.getStartCommand() != null && !buildPlan.getStartCommand().isBlank())
                ? buildPlan.getStartCommand().trim()
                : pm + " start";

        String buildStep = (buildPlan.getBuildCommand() != null && !buildPlan.getBuildCommand().isBlank())
                ? "RUN " + buildPlan.getBuildCommand().trim() + "\n"
                : "";

        return String.format("""
                # --- Node.js Build generated by ShipIt Build Engine ---
                FROM node:20-alpine
                WORKDIR /app

                COPY package.json package-lock.json* yarn.lock* pnpm-lock.yaml* ./
                RUN %s

                COPY . .
                %s
                RUN addgroup -g 10001 -S shipitgroup && \\
                    adduser -u 10001 -S shipituser -G shipitgroup && \\
                    chown -R shipituser:shipitgroup /app

                USER shipituser
                ENV NODE_ENV=production
                ENV PORT=%d
                EXPOSE %d

                CMD ["sh", "-c", "%s"]
                """,
                installCmd,
                buildStep,
                port,
                port,
                startCommand.replace("\"", "\\\"")
        );
    }

    /**
     * Synthesizes a multi-stage Node + Nginx Dockerfile for React / Vite static SPAs.
     */
    public String synthesizeNodeStaticSpaDockerfile(BuildPlan buildPlan) {
        String pm = resolvePackageManager(buildPlan);
        String installCmd = buildNodeInstallCommand(pm);
        String buildCommand = (buildPlan.getBuildCommand() != null && !buildPlan.getBuildCommand().isBlank())
                ? buildPlan.getBuildCommand().trim()
                : pm + " run build";
        String outputDir = (buildPlan.getOutputDirectory() != null && !buildPlan.getOutputDirectory().isBlank())
                ? buildPlan.getOutputDirectory().trim()
                : "dist";
        int port = buildPlan.getPort() > 0 ? buildPlan.getPort() : 8080;

        return String.format("""
                # --- Multi-Stage SPA Build generated by ShipIt Build Engine ---
                FROM node:20-alpine AS builder
                WORKDIR /build

                COPY package.json package-lock.json* yarn.lock* pnpm-lock.yaml* ./
                RUN %s

                COPY . .
                RUN %s

                FROM nginx:alpine AS runner
                RUN printf 'server {\\n    listen %d;\\n    server_name _;\\n    root /usr/share/nginx/html;\\n    index index.html;\\n    location / {\\n        try_files $uri $uri/ /index.html;\\n    }\\n}\\n' > /etc/nginx/conf.d/default.conf

                COPY --from=builder /build/%s /usr/share/nginx/html

                EXPOSE %d
                CMD ["nginx", "-g", "daemon off;"]
                """,
                installCmd,
                buildCommand,
                port,
                outputDir,
                port
        );
    }

    private String resolvePackageManager(BuildPlan buildPlan) {
        if (buildPlan.getNodePackageManager() != null && !buildPlan.getNodePackageManager().isBlank()) {
            return buildPlan.getNodePackageManager().trim();
        }
        return "npm";
    }

    private String buildNodeInstallCommand(String packageManager) {
        return switch (packageManager) {
            case "pnpm" -> "corepack enable && (pnpm install --frozen-lockfile || pnpm install)";
            case "yarn" -> "corepack enable && (yarn install --frozen-lockfile || yarn install)";
            default -> "npm ci --no-audit --no-fund || npm install --no-audit --no-fund";
        };
    }
}
