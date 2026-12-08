package com.shipit.backend.intelligence.service;

import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.deployment.repository.DeploymentRepository;
import com.shipit.backend.intelligence.analyzer.RuleBasedLogAnalyzer;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.model.FailureCategory;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.entity.DeploymentStage;
import com.shipit.backend.log.repository.DeploymentLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeploymentDoctorServiceTest {

    @Mock
    private DeploymentRepository deploymentRepository;

    @Mock
    private DeploymentLogRepository deploymentLogRepository;

    @Spy
    private RuleBasedLogAnalyzer logAnalyzer = new RuleBasedLogAnalyzer();

    @InjectMocks
    private DeploymentDoctorService doctorService;

    @Test
    void shouldDiagnoseDeploymentForAuthorizedUser() {
        UUID userId = UUID.randomUUID();
        UUID depId = UUID.randomUUID();
        Deployment deployment = Deployment.builder()
                .id(depId)
                .status(DeploymentStatus.FAILED)
                .build();

        DeploymentLog log = DeploymentLog.builder()
                .sequenceNumber(1)
                .stage(DeploymentStage.CLONING)
                .message("GIT_CLONE_FAILED: Remote branch 'develop' not found")
                .build();

        when(deploymentRepository.findByIdAndUserId(depId, userId)).thenReturn(Optional.of(deployment));
        when(deploymentLogRepository.findByDeploymentIdOrderBySequenceNumberAsc(depId)).thenReturn(List.of(log));

        DeploymentDiagnosisResponse response = doctorService.diagnoseDeployment(userId, depId);

        assertThat(response.isFailureDetected()).isTrue();
        assertThat(response.getCategory()).isEqualTo(FailureCategory.GIT_CLONE_FAILURE);
    }

    @Test
    void shouldThrowNotFoundWhenDeploymentDoesNotBelongToUser() {
        UUID userId = UUID.randomUUID();
        UUID depId = UUID.randomUUID();
        when(deploymentRepository.findByIdAndUserId(depId, userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> doctorService.diagnoseDeployment(userId, depId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
