package com.shipit.backend.routing.service;

import com.shipit.backend.common.exception.ConflictException;
import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.deployment.repository.DeploymentRepository;
import com.shipit.backend.project.entity.Project;
import com.shipit.backend.project.repository.ProjectRepository;
import com.shipit.backend.routing.config.RoutingProperties;
import com.shipit.backend.routing.dto.AppRouteResponse;
import com.shipit.backend.routing.dto.UpdateAppRouteRequest;
import com.shipit.backend.routing.entity.AppRoute;
import com.shipit.backend.routing.proxy.NginxConfigGenerator;
import com.shipit.backend.routing.repository.AppRouteRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Coordinates deterministic application identifiers, generated subdomains,
 * container port bindings, Nginx configuration sync, and gateway routing lookup.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReverseProxyService {

    private final AppRouteRepository appRouteRepository;
    private final ProjectRepository projectRepository;
    private final DeploymentRepository deploymentRepository;
    private final RoutingProperties routingProperties;
    private final NginxConfigGenerator nginxConfigGenerator;

    @Transactional
    public AppRouteResponse getProjectRoute(UUID userId, UUID projectId) {
        Project project = projectRepository.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + projectId));

        AppRoute route = ensureRouteForProject(project);
        return toResponse(route);
    }

    @Transactional
    public List<AppRouteResponse> listUserRoutes(UUID userId) {
        return projectRepository.findAllByUserId(userId).stream()
                .map(this::ensureRouteForProject)
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AppRouteResponse updateProjectRoute(UUID userId, UUID projectId, UpdateAppRouteRequest request) {
        Project project = projectRepository.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + projectId));

        AppRoute route = ensureRouteForProject(project);
        String oldIdentifier = route.getAppIdentifier();
        boolean changed = false;

        if (request.getAppIdentifier() != null && !request.getAppIdentifier().isBlank()) {
            String normalizedId = normalizeSlug(request.getAppIdentifier());
            if (!normalizedId.equals(route.getAppIdentifier())) {
                if (appRouteRepository.existsByAppIdentifier(normalizedId)) {
                    throw new ConflictException(
                            "Application identifier '" + normalizedId + "' is already in use",
                            "APP_IDENTIFIER_EXISTS"
                    );
                }
                String candidateSubdomain = buildSubdomain(normalizedId);
                if (appRouteRepository.existsBySubdomainIgnoreCase(candidateSubdomain)) {
                    throw new ConflictException(
                            "Subdomain '" + candidateSubdomain + "' is already in use",
                            "SUBDOMAIN_EXISTS"
                    );
                }
                route.setAppIdentifier(normalizedId);
                route.setSubdomain(candidateSubdomain);
                changed = true;
            }
        }

        if (request.getHttpsEnabled() != null && request.getHttpsEnabled() != route.isHttpsEnabled()) {
            route.setHttpsEnabled(request.getHttpsEnabled());
            changed = true;
        }

        if (changed) {
            if (!oldIdentifier.equals(route.getAppIdentifier())) {
                nginxConfigGenerator.deleteConfigFile(oldIdentifier);
            }
            syncNginxAndTimestamp(route);
            route = appRouteRepository.save(route);
        }

        return toResponse(route);
    }

    @Transactional
    public AppRouteResponse forceSyncProjectRoute(UUID userId, UUID projectId) {
        Project project = projectRepository.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + projectId));

        AppRoute route = ensureRouteForProject(project);
        backfillFromLatestSuccessfulDeployment(project.getId(), route);
        syncNginxAndTimestamp(route);
        route = appRouteRepository.save(route);
        return toResponse(route);
    }

    @Transactional
    public String getNginxConfig(UUID userId, UUID projectId) {
        Project project = projectRepository.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found with id: " + projectId));

        AppRoute route = ensureRouteForProject(project);
        return nginxConfigGenerator.renderServerBlock(route);
    }

    /**
     * Updates or creates the project's reverse-proxy route after a successful deployment or rollback.
     */
    @Transactional
    public AppRouteResponse syncDeploymentRoute(Project project, Deployment deployment, Integer hostPort) {
        if (project == null || project.getId() == null) {
            return null;
        }

        AppRoute route = appRouteRepository.findByProjectId(project.getId())
                .orElseGet(() -> createDefaultRoute(project));

        if (deployment != null) {
            route.setActiveDeploymentId(deployment.getId());
            route.setContainerId(deployment.getContainerId());
        }

        Integer resolvedPort = (hostPort != null && hostPort > 0)
                ? hostPort
                : (deployment != null ? deployment.getContainerPort() : null);

        if (resolvedPort != null && resolvedPort > 0) {
            route.setTargetPort(resolvedPort);
            route.setActive(true);
        } else {
            route.setActive(false);
        }

        syncNginxAndTimestamp(route);
        AppRoute saved = appRouteRepository.save(route);
        log.info("Synced reverse proxy route '{}' -> http://{}:{}",
                saved.getSubdomain(), routingProperties.getUpstreamHost(), saved.getTargetPort());
        return toResponse(saved);
    }

    /**
     * Marks a route active again when its container is restarted.
     */
    @Transactional
    public void activateProjectRoute(UUID projectId, Deployment deployment, Integer hostPort) {
        if (projectId == null) {
            return;
        }
        appRouteRepository.findByProjectId(projectId).ifPresent(route -> {
            if (deployment != null) {
                route.setActiveDeploymentId(deployment.getId());
                route.setContainerId(deployment.getContainerId());
            }
            if (hostPort != null && hostPort > 0) {
                route.setTargetPort(hostPort);
            }
            route.setActive(route.getTargetPort() != null && route.getTargetPort() > 0);
            syncNginxAndTimestamp(route);
            appRouteRepository.save(route);
        });
    }

    /**
     * Marks a route offline when its container is stopped.
     */
    @Transactional
    public void deactivateProjectRoute(UUID projectId) {
        if (projectId == null) {
            return;
        }
        appRouteRepository.findByProjectId(projectId).ifPresent(route -> {
            route.setActive(false);
            syncNginxAndTimestamp(route);
            appRouteRepository.save(route);
        });
    }

    @Transactional(readOnly = true)
    public Optional<AppRoute> resolveByIdentifier(String appIdentifier) {
        if (appIdentifier == null || appIdentifier.isBlank()) {
            return Optional.empty();
        }
        return appRouteRepository.findByAppIdentifier(appIdentifier.trim().toLowerCase(Locale.ROOT));
    }

    @Transactional(readOnly = true)
    public Optional<AppRoute> resolveByHostHeader(String hostHeader) {
        if (hostHeader == null || hostHeader.isBlank()) {
            return Optional.empty();
        }
        String hostOnly = hostHeader.split(":")[0].trim().toLowerCase(Locale.ROOT);
        Optional<AppRoute> exact = appRouteRepository.findBySubdomainIgnoreCase(hostOnly);
        if (exact.isPresent()) {
            return exact;
        }
        // Convenience fallback for *.localhost local testing (e.g. myapp.localhost -> myapp)
        if (hostOnly.endsWith(".localhost")) {
            String slug = hostOnly.substring(0, hostOnly.length() - ".localhost".length());
            return appRouteRepository.findByAppIdentifier(slug);
        }
        return Optional.empty();
    }

    private AppRoute ensureRouteForProject(Project project) {
        Optional<AppRoute> existing = appRouteRepository.findByProjectId(project.getId());
        if (existing.isPresent()) {
            AppRoute route = existing.get();
            if (route.getTargetPort() == null) {
                if (backfillFromLatestSuccessfulDeployment(project.getId(), route)) {
                    syncNginxAndTimestamp(route);
                    route = appRouteRepository.save(route);
                }
            }
            return route;
        }

        AppRoute created = createDefaultRoute(project);
        backfillFromLatestSuccessfulDeployment(project.getId(), created);
        syncNginxAndTimestamp(created);
        return appRouteRepository.save(created);
    }

    private boolean backfillFromLatestSuccessfulDeployment(UUID projectId, AppRoute route) {
        Optional<Deployment> latestSuccess = deploymentRepository
                .findTopByProjectIdAndStatusOrderByCreatedAtDesc(projectId, DeploymentStatus.SUCCESS);
        if (latestSuccess.isPresent()) {
            Deployment dep = latestSuccess.get();
            if (dep.getContainerPort() != null && dep.getContainerPort() > 0) {
                route.setTargetPort(dep.getContainerPort());
                route.setActiveDeploymentId(dep.getId());
                route.setContainerId(dep.getContainerId());
                route.setActive(dep.getContainerId() != null && !dep.getContainerId().isBlank());
                return true;
            }
        }
        return false;
    }

    private AppRoute createDefaultRoute(Project project) {
        String identifier = allocateUniqueIdentifier(project.getName(), project.getId());
        String subdomain = buildSubdomain(identifier);

        return AppRoute.builder()
                .project(project)
                .appIdentifier(identifier)
                .subdomain(subdomain)
                .active(false)
                .httpsEnabled("https".equalsIgnoreCase(routingProperties.getScheme()))
                .build();
    }

    private String allocateUniqueIdentifier(String projectName, UUID projectId) {
        String base = normalizeSlug(projectName);
        if (!appRouteRepository.existsByAppIdentifier(base)
                && !appRouteRepository.existsBySubdomainIgnoreCase(buildSubdomain(base))) {
            return base;
        }

        String shortSuffix = projectId != null
                ? projectId.toString().substring(0, 6).toLowerCase(Locale.ROOT)
                : "app";
        String candidate = trimSlugWithSuffix(base, shortSuffix);
        int counter = 1;
        while (appRouteRepository.existsByAppIdentifier(candidate)
                || appRouteRepository.existsBySubdomainIgnoreCase(buildSubdomain(candidate))) {
            candidate = trimSlugWithSuffix(base, shortSuffix + "-" + counter++);
        }
        return candidate;
    }

    private String normalizeSlug(String raw) {
        if (raw == null || raw.isBlank()) {
            return "app";
        }
        String slug = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            return "app";
        }
        if (slug.length() == 1) {
            return slug + "-app";
        }
        return slug.length() > 50 ? slug.substring(0, 50).replaceAll("-+$", "") : slug;
    }

    private String trimSlugWithSuffix(String base, String suffix) {
        int maxBaseLen = Math.max(2, 63 - suffix.length() - 1);
        String trimmedBase = base.length() > maxBaseLen ? base.substring(0, maxBaseLen).replaceAll("-+$", "") : base;
        return trimmedBase + "-" + suffix;
    }

    private String buildSubdomain(String identifier) {
        String domain = routingProperties.getBaseDomain() != null && !routingProperties.getBaseDomain().isBlank()
                ? routingProperties.getBaseDomain().trim().toLowerCase(Locale.ROOT)
                : "shipit.local";
        return identifier + "." + domain;
    }

    private void syncNginxAndTimestamp(AppRoute route) {
        String path = nginxConfigGenerator.writeConfigFile(route);
        if (path != null) {
            route.setNginxConfigPath(path);
        }
        route.setLastSyncedAt(Instant.now());
    }

    public AppRouteResponse toResponse(AppRoute route) {
        String scheme = route.isHttpsEnabled() ? "https" : "http";
        String subdomainUrl = scheme + "://" + route.getSubdomain();

        String gatewayBase = routingProperties.getGatewayBaseUrl() != null
                ? routingProperties.getGatewayBaseUrl().replaceAll("/+$", "")
                : "http://localhost:8080";
        String proxyUrl = gatewayBase + "/apps/" + route.getAppIdentifier() + "/";

        String directUrl = (route.getTargetPort() != null && route.getTargetPort() > 0)
                ? "http://localhost:" + route.getTargetPort()
                : null;

        return AppRouteResponse.builder()
                .id(route.getId())
                .projectId(route.getProject() != null ? route.getProject().getId() : null)
                .projectName(route.getProject() != null ? route.getProject().getName() : null)
                .appIdentifier(route.getAppIdentifier())
                .subdomain(route.getSubdomain())
                .subdomainUrl(subdomainUrl)
                .proxyUrl(proxyUrl)
                .directUrl(directUrl)
                .targetPort(route.getTargetPort())
                .activeDeploymentId(route.getActiveDeploymentId())
                .containerId(route.getContainerId())
                .active(route.isActive())
                .httpsEnabled(route.isHttpsEnabled())
                .nginxConfigPath(route.getNginxConfigPath())
                .nginxConfigPreview(nginxConfigGenerator.renderServerBlock(route))
                .lastSyncedAt(route.getLastSyncedAt())
                .createdAt(route.getCreatedAt())
                .updatedAt(route.getUpdatedAt())
                .build();
    }
}
