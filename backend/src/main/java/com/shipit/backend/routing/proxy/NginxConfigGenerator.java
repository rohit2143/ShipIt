package com.shipit.backend.routing.proxy;

import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.entity.AppRoute;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/**
 * Generates and persists per-application Nginx virtual-host configurations
 * for local development or hosted VPS reverse-proxy routing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NginxConfigGenerator {

    private final RoutingProperties routingProperties;

    public String renderServerBlock(AppRoute route) {
        if (route == null) {
            throw new IllegalArgumentException("AppRoute must not be null");
        }

        String serverName = sanitizeHost(route.getSubdomain());
        String upstreamHost = sanitizeHost(routingProperties.getUpstreamHost());
        boolean hasUpstream = route.isActive() && route.getTargetPort() != null && route.getTargetPort() > 0;
        String appId = sanitizeIdentifier(route.getAppIdentifier());

        StringBuilder sb = new StringBuilder();
        sb.append("# Managed by ShipIt Reverse Proxy (Module 12)\n");
        sb.append("# App Identifier: ").append(appId).append('\n');

        if (route.isHttpsEnabled()) {
            sb.append("server {\n");
            sb.append("    listen 80;\n");
            sb.append("    server_name ").append(serverName).append(";\n");
            sb.append("    return 301 https://$host$request_uri;\n");
            sb.append("}\n\n");

            sb.append("server {\n");
            sb.append("    listen 443 ssl http2;\n");
            sb.append("    server_name ").append(serverName).append(";\n\n");
            sb.append("    ssl_certificate /etc/letsencrypt/live/").append(serverName).append("/fullchain.pem;\n");
            sb.append("    ssl_certificate_key /etc/letsencrypt/live/").append(serverName).append("/privkey.pem;\n\n");
        } else {
            sb.append("server {\n");
            sb.append("    listen 80;\n");
            sb.append("    server_name ").append(serverName).append(";\n\n");
        }

        sb.append("    add_header X-ShipIt-App \"").append(appId).append("\" always;\n\n");
        sb.append("    location / {\n");

        if (hasUpstream) {
            sb.append("        proxy_pass http://").append(upstreamHost).append(':').append(route.getTargetPort()).append(";\n");
            sb.append("        proxy_http_version 1.1;\n");
            sb.append("        proxy_set_header Upgrade $http_upgrade;\n");
            sb.append("        proxy_set_header Connection \"upgrade\";\n");
            sb.append("        proxy_set_header Host $host;\n");
            sb.append("        proxy_set_header X-Real-IP $remote_addr;\n");
            sb.append("        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;\n");
            sb.append("        proxy_set_header X-Forwarded-Proto $scheme;\n");
            sb.append("        proxy_read_timeout 120s;\n");
        } else {
            sb.append("        default_type application/json;\n");
            sb.append("        return 503 '{\"error\":\"APPLICATION_OFFLINE\",\"app\":\"").append(appId).append("\"}';\n");
        }

        sb.append("    }\n");
        sb.append("}\n");

        return sb.toString();
    }

    public String writeConfigFile(AppRoute route) {
        String content = renderServerBlock(route);
        String fileName = sanitizeIdentifier(route.getAppIdentifier()) + ".conf";

        try {
            Path baseDir = Path.of(routingProperties.getNginxConfigDir()).toAbsolutePath().normalize();
            Files.createDirectories(baseDir);

            Path targetFile = baseDir.resolve(fileName).normalize();
            if (!targetFile.startsWith(baseDir)) {
                throw new SecurityException("Resolved Nginx config path escaped configured directory");
            }

            Files.writeString(targetFile, content, StandardCharsets.UTF_8);
            log.debug("Wrote Nginx configuration file for '{}' at {}", route.getAppIdentifier(), targetFile);

            if (routingProperties.isNginxReloadEnabled()) {
                reloadNginxSafely();
            }

            return targetFile.toString();
        } catch (IOException e) {
            log.warn("Failed to write Nginx configuration for '{}': {}", route.getAppIdentifier(), e.getMessage());
            return null;
        }
    }

    public void deleteConfigFile(String appIdentifier) {
        if (appIdentifier == null || appIdentifier.isBlank()) {
            return;
        }
        String fileName = sanitizeIdentifier(appIdentifier) + ".conf";
        try {
            Path baseDir = Path.of(routingProperties.getNginxConfigDir()).toAbsolutePath().normalize();
            Path targetFile = baseDir.resolve(fileName).normalize();
            if (targetFile.startsWith(baseDir) && Files.deleteIfExists(targetFile)) {
                log.debug("Removed Nginx config file {}", targetFile);
                if (routingProperties.isNginxReloadEnabled()) {
                    reloadNginxSafely();
                }
            }
        } catch (IOException e) {
            log.warn("Failed to delete Nginx config for '{}': {}", appIdentifier, e.getMessage());
        }
    }

    private void reloadNginxSafely() {
        String cmd = routingProperties.getNginxReloadCommand();
        if (cmd == null || cmd.isBlank()) {
            return;
        }
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd.trim().split("\\s+"));
            Process process = pb.start();
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                log.warn("Nginx reload command timed out: {}", cmd);
            } else if (process.exitValue() != 0) {
                log.warn("Nginx reload command exited with status {}", process.exitValue());
            } else {
                log.info("Reloaded Nginx routing configuration cleanly");
            }
        } catch (Exception e) {
            log.warn("Unable to reload Nginx daemon ({}): {}", cmd, e.getMessage());
        }
    }

    private String sanitizeHost(String raw) {
        if (raw == null || raw.isBlank()) {
            return "localhost";
        }
        return raw.replaceAll("[^a-zA-Z0-9.-]", "").toLowerCase();
    }

    private String sanitizeIdentifier(String raw) {
        if (raw == null || raw.isBlank()) {
            return "app";
        }
        return raw.replaceAll("[^a-zA-Z0-9-]", "-").toLowerCase();
    }
}
