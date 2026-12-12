package com.shipit.backend.routing.service;

import com.shipit.backend.common.exception.ConflictException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReverseProxyServiceTest {

    @Mock
    private AppRouteRepository appRouteRepository;
    @Mock
    private ProjectRepository projectRepository;
    @Mock
    private DeploymentRepository deploymentRepository;
    @Mock
    private NginxConfigGenerator nginxConfigGenerator;

    private RoutingProperties routingProperties;
    private ReverseProxyService reverseProxyService;

    private UUID userId;
    private UUID projectId;
    private Project project;

    @BeforeEach
    void setUp() {
        routingProperties = new RoutingProperties();
        routingProperties.setBaseDomain("shipit.local");
        routingProperties.setScheme("http");
        routingProperties.setGatewayBaseUrl("http://localhost:8080");
        routingProperties.setUpstreamHost("127.0.0.1");

        reverseProxyService = new ReverseProxyService(
                appRouteRepository,
                projectRepository,
                deploymentRepository,
                routingProperties,
                nginxConfigGenerator
        );

        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        project = Project.builder()
                .id(projectId)
                .name("Chat App Backend")
                .normalizedName("chat app backend")
                .port(8080)
                .build();
    }

    @Test
    @DisplayName("Should provision unique route and backfill active port from latest SUCCESS deployment")
    void shouldProvisionAndBackfillRoute() {
        UUID depId = UUID.randomUUID();
        Deployment activeDep = Deployment.builder()
                .id(depId)
                .project(project)
                .status(DeploymentStatus.SUCCESS)
                .containerId("cid-123")
                .containerPort(10001)
                .build();

        when(projectRepository.findByIdAndUserId(projectId, userId)).thenReturn(Optional.of(project));
        when(appRouteRepository.findByProjectId(projectId)).thenReturn(Optional.empty());
        when(appRouteRepository.existsByAppIdentifier("chat-app-backend")).thenReturn(false);
        when(appRouteRepository.existsBySubdomainIgnoreCase("chat-app-backend.shipit.local")).thenReturn(false);
        when(deploymentRepository.findTopByProjectIdAndStatusOrderByCreatedAtDesc(projectId, DeploymentStatus.SUCCESS))
                .thenReturn(Optional.of(activeDep));
        when(nginxConfigGenerator.writeConfigFile(any())).thenReturn("/tmp/shipit-nginx/chat-app-backend.conf");
        when(nginxConfigGenerator.renderServerBlock(any())).thenReturn("server { listen 80; }");
        when(appRouteRepository.save(any(AppRoute.class))).thenAnswer(inv -> inv.getArgument(0));

        AppRouteResponse response = reverseProxyService.getProjectRoute(userId, projectId);

        assertThat(response.getAppIdentifier()).isEqualTo("chat-app-backend");
        assertThat(response.getSubdomain()).isEqualTo("chat-app-backend.shipit.local");
        assertThat(response.getSubdomainUrl()).isEqualTo("http://chat-app-backend.shipit.local");
        assertThat(response.getProxyUrl()).isEqualTo("http://localhost:8080/apps/chat-app-backend/");
        assertThat(response.getDirectUrl()).isEqualTo("http://localhost:10001");
        assertThat(response.getTargetPort()).isEqualTo(10001);
        assertThat(response.isActive()).isTrue();
    }

    @Test
    @DisplayName("Should reject duplicate appIdentifier when updating route")
    void shouldRejectDuplicateIdentifier() {
        AppRoute existing = AppRoute.builder()
                .id(UUID.randomUUID())
                .project(project)
                .appIdentifier("chat-app-backend")
                .subdomain("chat-app-backend.shipit.local")
                .targetPort(10001)
                .active(true)
                .build();

        when(projectRepository.findByIdAndUserId(projectId, userId)).thenReturn(Optional.of(project));
        when(appRouteRepository.findByProjectId(projectId)).thenReturn(Optional.of(existing));
        when(appRouteRepository.existsByAppIdentifier("syncpad")).thenReturn(true);

        UpdateAppRouteRequest request = UpdateAppRouteRequest.builder()
                .appIdentifier("syncpad")
                .build();

        assertThatThrownBy(() -> reverseProxyService.updateProjectRoute(userId, projectId, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    @DisplayName("Should deactivate route when container stops")
    void shouldDeactivateRouteOnStop() {
        AppRoute route = AppRoute.builder()
                .id(UUID.randomUUID())
                .project(project)
                .appIdentifier("chat-app-backend")
                .subdomain("chat-app-backend.shipit.local")
                .targetPort(10001)
                .active(true)
                .build();

        when(appRouteRepository.findByProjectId(projectId)).thenReturn(Optional.of(route));

        reverseProxyService.deactivateProjectRoute(projectId);

        assertThat(route.isActive()).isFalse();
        verify(nginxConfigGenerator).writeConfigFile(route);
        verify(appRouteRepository).save(route);
    }

    @Test
    @DisplayName("Should ensure routes for all projects owned by user when listing routes")
    void shouldListAndEnsureRoutesForUserProjects() {
        AppRoute existingRoute = AppRoute.builder()
                .id(UUID.randomUUID())
                .project(project)
                .appIdentifier("chat-app-backend")
                .subdomain("chat-app-backend.shipit.local")
                .targetPort(10001)
                .active(true)
                .build();

        when(projectRepository.findAllByUserId(userId)).thenReturn(List.of(project));
        when(appRouteRepository.findByProjectId(projectId)).thenReturn(Optional.of(existingRoute));
        when(nginxConfigGenerator.renderServerBlock(existingRoute)).thenReturn("server { listen 80; }");

        List<AppRouteResponse> routes = reverseProxyService.listUserRoutes(userId);

        assertThat(routes).hasSize(1);
        assertThat(routes.get(0).getTargetPort()).isEqualTo(10001);
        assertThat(routes.get(0).isActive()).isTrue();
    }
}
