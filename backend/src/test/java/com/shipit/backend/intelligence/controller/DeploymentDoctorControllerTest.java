package com.shipit.backend.intelligence.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.exception.GlobalExceptionHandler;
import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.dto.LlmExplanation;
import com.shipit.backend.intelligence.model.ConfidenceLevel;
import com.shipit.backend.intelligence.model.FailureCategory;
import com.shipit.backend.intelligence.service.DeploymentDoctorService;
import com.shipit.backend.user.entity.Role;
import com.shipit.backend.user.entity.UserStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.MethodParameter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class DeploymentDoctorControllerTest {

    private MockMvc mockMvc;

    @Mock
    private DeploymentDoctorService doctorService;

    @InjectMocks
    private DeploymentDoctorController doctorController;

    private UUID userId;
    private UUID deploymentId;
    private UserPrincipal principal;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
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

        mockMvc = MockMvcBuilders.standaloneSetup(doctorController)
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

    @Test
    @DisplayName("GET diagnosis returns 200 OK with structured diagnosis")
    void shouldReturnDiagnosis() throws Exception {
        DeploymentDiagnosisResponse response = DeploymentDiagnosisResponse.builder()
                .deploymentId(deploymentId)
                .deploymentStatus(DeploymentStatus.FAILED)
                .failureDetected(true)
                .category(FailureCategory.LOOPBACK_BIND_OR_PORT_MISMATCH)
                .confidence(ConfidenceLevel.HIGH)
                .failureStage("HEALTH_CHECKING")
                .title("Container app bound to loopback (127.0.0.1) or mismatched port")
                .summary("Bound to 127.0.0.1")
                .confirmedFacts(List.of("Deployment status is FAILED"))
                .likelyCauses(List.of("Vite started without --host 0.0.0.0"))
                .possibleExplanations(List.of("Custom Dockerfile CMD uses npm run dev"))
                .suggestedFixes(List.of("Bind 0.0.0.0 and match EXPOSE port"))
                .evidence(List.of())
                .analyzedLogLines(12)
                .analyzedAt(Instant.now())
                .build();

        when(doctorService.diagnoseDeployment(userId, deploymentId)).thenReturn(response);

        mockMvc.perform(get("/api/v1/deployments/{deploymentId}/diagnosis", deploymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.category").value("LOOPBACK_BIND_OR_PORT_MISMATCH"))
                .andExpect(jsonPath("$.data.confidence").value("HIGH"));
    }

    @Test
    @DisplayName("GET diagnosis with includeAi=true invokes AI-enriched diagnosis")
    void shouldReturnAiEnrichedDiagnosisWhenRequested() throws Exception {
        DeploymentDiagnosisResponse response = DeploymentDiagnosisResponse.builder()
                .deploymentId(deploymentId)
                .deploymentStatus(DeploymentStatus.FAILED)
                .failureDetected(true)
                .category(FailureCategory.MAVEN_BUILD_FAILURE)
                .confidence(ConfidenceLevel.HIGH)
                .aiExplanation(LlmExplanation.builder()
                        .status("GENERATED")
                        .provider("ollama")
                        .model("llama3.2")
                        .narrative("Compilation failed due to a missing symbol.")
                        .actionableSteps(List.of("Run ./mvnw compile locally."))
                        .build())
                .build();

        when(doctorService.diagnoseDeployment(userId, deploymentId, true)).thenReturn(response);

        mockMvc.perform(get("/api/v1/deployments/{deploymentId}/diagnosis", deploymentId)
                        .queryParam("includeAi", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.category").value("MAVEN_BUILD_FAILURE"))
                .andExpect(jsonPath("$.data.aiExplanation.status").value("GENERATED"))
                .andExpect(jsonPath("$.data.aiExplanation.provider").value("ollama"));
    }

    @Test
    @DisplayName("GET diagnosis returns 404 when deployment not found")
    void shouldReturn404WhenDeploymentNotFound() throws Exception {
        when(doctorService.diagnoseDeployment(userId, deploymentId))
                .thenThrow(new ResourceNotFoundException("Deployment not found"));

        mockMvc.perform(get("/api/v1/deployments/{deploymentId}/diagnosis", deploymentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false));
    }
}
