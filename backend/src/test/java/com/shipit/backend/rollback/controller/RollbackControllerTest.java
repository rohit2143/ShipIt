package com.shipit.backend.rollback.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.exception.ConflictException;
import com.shipit.backend.common.exception.GlobalExceptionHandler;
import com.shipit.backend.deployment.dto.DeploymentResponse;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.deployment.entity.DeploymentTrigger;
import com.shipit.backend.rollback.dto.RollbackCandidateResponse;
import com.shipit.backend.rollback.dto.RollbackHistoryResponse;
import com.shipit.backend.rollback.entity.RollbackStatus;
import com.shipit.backend.rollback.service.RollbackService;
import com.shipit.backend.user.entity.Role;
import com.shipit.backend.user.entity.UserStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class RollbackControllerTest {

    private MockMvc mockMvc;

    @Mock
    private RollbackService rollbackService;

    @InjectMocks
    private RollbackController rollbackController;

    private UUID userId;
    private UUID projectId;
    private UUID deploymentId;
    private UserPrincipal principal;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        deploymentId = UUID.randomUUID();
        principal = new UserPrincipal(
                userId,
                "Rohit Dev",
                "rohit@shipit.dev",
                null,
                Role.ROLE_USER,
                UserStatus.ACTIVE,
                true,
                List.of()
        );

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities())
        );

        mockMvc = MockMvcBuilders.standaloneSetup(rollbackController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new HandlerMethodArgumentResolver() {
                    @Override
                    public boolean supportsParameter(MethodParameter parameter) {
                        return parameter.getParameterType().equals(UserPrincipal.class);
                    }

                    @Override
                    public Object resolveArgument(
                            MethodParameter parameter,
                            ModelAndViewContainer mavContainer,
                            NativeWebRequest webRequest,
                            WebDataBinderFactory binderFactory
                    ) {
                        return principal;
                    }
                })
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET rollback candidates returns 200 OK")
    void shouldListRollbackCandidates() throws Exception {
        RollbackCandidateResponse candidate = RollbackCandidateResponse.builder()
                .deploymentId(deploymentId)
                .trigger(DeploymentTrigger.MANUAL)
                .commitBranch("main")
                .commitSha("abc1234")
                .dockerImageTag("shipit/syncpad:abc1234")
                .active(false)
                .imageAvailable(true)
                .eligible(true)
                .createdAt(Instant.now())
                .build();

        when(rollbackService.getRollbackCandidates(userId, projectId)).thenReturn(List.of(candidate));

        mockMvc.perform(get("/api/v1/projects/{projectId}/rollbacks/candidates", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].deploymentId").value(deploymentId.toString()))
                .andExpect(jsonPath("$.data[0].eligible").value(true));
    }

    @Test
    @DisplayName("GET rollback history returns 200 OK")
    void shouldGetRollbackHistory() throws Exception {
        RollbackHistoryResponse historyEntry = RollbackHistoryResponse.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .targetDeploymentId(deploymentId)
                .rollbackDeploymentId(UUID.randomUUID())
                .dockerImageTag("shipit/syncpad:abc1234")
                .status(RollbackStatus.SUCCEEDED)
                .reason("Hotfix rollback")
                .createdAt(Instant.now())
                .build();

        when(rollbackService.getRollbackHistory(userId, projectId)).thenReturn(List.of(historyEntry));

        mockMvc.perform(get("/api/v1/projects/{projectId}/rollbacks", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data[0].reason").value("Hotfix rollback"));
    }

    @Test
    @DisplayName("POST trigger rollback returns 201 Created")
    void shouldTriggerRollback() throws Exception {
        DeploymentResponse response = DeploymentResponse.builder()
                .id(UUID.randomUUID())
                .projectId(projectId)
                .status(DeploymentStatus.QUEUED)
                .trigger(DeploymentTrigger.ROLLBACK)
                .rollbackFromDeploymentId(deploymentId)
                .dockerImageTag("shipit/syncpad:abc1234")
                .build();

        when(rollbackService.triggerRollback(eq(userId), eq(deploymentId), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/deployments/{deploymentId}/rollback", deploymentId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Revert broken deploy\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.trigger").value("ROLLBACK"))
                .andExpect(jsonPath("$.data.rollbackFromDeploymentId").value(deploymentId.toString()));
    }

    @Test
    @DisplayName("POST trigger rollback returns 409 Conflict when image is missing")
    void shouldReturnConflictWhenRollbackImageMissing() throws Exception {
        when(rollbackService.triggerRollback(eq(userId), eq(deploymentId), any()))
                .thenThrow(new ConflictException("Preserved Docker image was not found", "ROLLBACK_IMAGE_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/deployments/{deploymentId}/rollback", deploymentId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("ROLLBACK_IMAGE_NOT_FOUND"));
    }
}
