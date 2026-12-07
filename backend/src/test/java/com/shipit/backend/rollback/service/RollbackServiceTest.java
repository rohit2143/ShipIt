package com.shipit.backend.rollback.service;

import com.shipit.backend.common.exception.BadRequestException;
import com.shipit.backend.common.exception.ConflictException;
import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.container.service.DockerContainerService;
import com.shipit.backend.deployment.dto.DeploymentResponse;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.deployment.entity.DeploymentTrigger;
import com.shipit.backend.deployment.repository.DeploymentRepository;
import com.shipit.backend.job.entity.DeploymentJob;
import com.shipit.backend.job.entity.JobType;
import com.shipit.backend.job.service.DeploymentJobService;
import com.shipit.backend.project.entity.Project;
import com.shipit.backend.project.entity.ProjectStatus;
import com.shipit.backend.project.repository.ProjectRepository;
import com.shipit.backend.rollback.dto.RollbackCandidateResponse;
import com.shipit.backend.rollback.dto.RollbackHistoryResponse;
import com.shipit.backend.rollback.dto.TriggerRollbackRequest;
import com.shipit.backend.rollback.entity.RollbackRecord;
import com.shipit.backend.rollback.entity.RollbackStatus;
import com.shipit.backend.rollback.repository.RollbackRecordRepository;
import com.shipit.backend.user.entity.Role;
import com.shipit.backend.user.entity.User;
import com.shipit.backend.user.entity.UserStatus;
import com.shipit.backend.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RollbackServiceTest {

    @Mock
    private DeploymentRepository deploymentRepository;

    @Mock
    private ProjectRepository projectRepository;

    @Mock
    private RollbackRecordRepository rollbackRecordRepository;

    @Mock
    private UserService userService;

    @Mock
    private DeploymentJobService deploymentJobService;

    @Mock
    private DockerContainerService dockerContainerService;

    @InjectMocks
    private RollbackService rollbackService;

    private UUID userId;
    private UUID projectId;
    private UUID targetDeploymentId;
    private User user;
    private Project project;
    private Deployment targetDeployment;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        projectId = UUID.randomUUID();
        targetDeploymentId = UUID.randomUUID();

        user = User.builder()
                .id(userId)
                .name("Rohit Dev")
                .email("rohit@shipit.dev")
                .role(Role.ROLE_USER)
                .status(UserStatus.ACTIVE)
                .build();

        project = Project.builder()
                .id(projectId)
                .user(user)
                .name("SyncPad")
                .normalizedName("syncpad")
                .deploymentBranch("main")
                .port(8080)
                .status(ProjectStatus.ACTIVE)
                .build();

        targetDeployment = Deployment.builder()
                .id(targetDeploymentId)
                .project(project)
                .status(DeploymentStatus.SUCCESS)
                .trigger(DeploymentTrigger.MANUAL)
                .commitBranch("main")
                .commitSha("abc1234")
                .dockerImageTag("shipit/syncpad:prev01")
                .queuedAt(Instant.now().minusSeconds(600))
                .finishedAt(Instant.now().minusSeconds(500))
                .build();
    }

    @Test
    @DisplayName("Should list rollback candidates with image availability and active state")
    void shouldListRollbackCandidates() {
        Deployment activeDep = Deployment.builder()
                .id(UUID.randomUUID())
                .project(project)
                .status(DeploymentStatus.SUCCESS)
                .trigger(DeploymentTrigger.MANUAL)
                .commitBranch("main")
                .dockerImageTag("shipit/syncpad:curr02")
                .containerId("container-123")
                .build();

        when(projectRepository.findByIdAndUserId(projectId, userId)).thenReturn(Optional.of(project));
        when(deploymentRepository.findAllByProjectIdAndStatusOrderByCreatedAtDesc(projectId, DeploymentStatus.SUCCESS))
                .thenReturn(List.of(activeDep, targetDeployment));
        when(dockerContainerService.imageExists("shipit/syncpad:curr02")).thenReturn(true);
        when(dockerContainerService.imageExists("shipit/syncpad:prev01")).thenReturn(true);

        List<RollbackCandidateResponse> candidates = rollbackService.getRollbackCandidates(userId, projectId);

        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0).isActive()).isTrue();
        assertThat(candidates.get(0).isEligible()).isFalse();
        assertThat(candidates.get(1).isActive()).isFalse();
        assertThat(candidates.get(1).isImageAvailable()).isTrue();
        assertThat(candidates.get(1).isEligible()).isTrue();
    }

    @Test
    @DisplayName("Should trigger rollback successfully, persist RollbackRecord, and enqueue priority ROLLBACK job")
    void shouldTriggerRollbackSuccessfully() {
        UUID activeId = UUID.randomUUID();
        Deployment activeDeployment = Deployment.builder()
                .id(activeId)
                .project(project)
                .status(DeploymentStatus.SUCCESS)
                .containerId("active-container-id")
                .build();

        when(userService.getById(userId)).thenReturn(user);
        when(deploymentRepository.findByIdAndUserId(targetDeploymentId, userId)).thenReturn(Optional.of(targetDeployment));
        when(deploymentRepository.existsByProjectIdAndStatusIn(eq(projectId), any())).thenReturn(false);
        when(dockerContainerService.imageExists("shipit/syncpad:prev01")).thenReturn(true);
        when(deploymentRepository.findTopByProjectIdAndContainerIdIsNotNullOrderByCreatedAtDesc(projectId))
                .thenReturn(Optional.of(activeDeployment));
        when(deploymentRepository.save(any(Deployment.class))).thenAnswer(inv -> {
            Deployment d = inv.getArgument(0);
            if (d.getId() == null) d.setId(UUID.randomUUID());
            return d;
        });
        when(rollbackRecordRepository.save(any(RollbackRecord.class))).thenAnswer(inv -> inv.getArgument(0));
        when(deploymentJobService.createJob(any(Deployment.class), eq(JobType.ROLLBACK), eq(1)))
                .thenReturn(DeploymentJob.builder().id(UUID.randomUUID()).type(JobType.ROLLBACK).build());

        DeploymentResponse response = rollbackService.triggerRollback(
                userId, targetDeploymentId, new TriggerRollbackRequest("Regression in v2"));

        assertThat(response.getTrigger()).isEqualTo(DeploymentTrigger.ROLLBACK);
        assertThat(response.getRollbackFromDeploymentId()).isEqualTo(targetDeploymentId);
        assertThat(response.getDockerImageTag()).isEqualTo("shipit/syncpad:prev01");
        assertThat(response.getStatus()).isEqualTo(DeploymentStatus.QUEUED);

        ArgumentCaptor<RollbackRecord> recordCaptor = ArgumentCaptor.forClass(RollbackRecord.class);
        verify(rollbackRecordRepository).save(recordCaptor.capture());
        assertThat(recordCaptor.getValue().getStatus()).isEqualTo(RollbackStatus.IN_PROGRESS);
        assertThat(recordCaptor.getValue().getPreviousDeploymentId()).isEqualTo(activeId);
        assertThat(recordCaptor.getValue().getReason()).isEqualTo("Regression in v2");

        verify(deploymentJobService).createJob(any(Deployment.class), eq(JobType.ROLLBACK), eq(1));
    }

    @Test
    @DisplayName("Should reject rollback when target deployment is not SUCCESS")
    void shouldRejectNonSuccessTarget() {
        targetDeployment.setStatus(DeploymentStatus.FAILED);
        when(userService.getById(userId)).thenReturn(user);
        when(deploymentRepository.findByIdAndUserId(targetDeploymentId, userId)).thenReturn(Optional.of(targetDeployment));

        assertThatThrownBy(() -> rollbackService.triggerRollback(userId, targetDeploymentId, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("successful deployment");

        verifyNoInteractions(deploymentJobService);
    }

    @Test
    @DisplayName("Should reject rollback when preserved Docker image is missing")
    void shouldRejectMissingDockerImage() {
        when(userService.getById(userId)).thenReturn(user);
        when(deploymentRepository.findByIdAndUserId(targetDeploymentId, userId)).thenReturn(Optional.of(targetDeployment));
        when(deploymentRepository.existsByProjectIdAndStatusIn(eq(projectId), any())).thenReturn(false);
        when(dockerContainerService.imageExists("shipit/syncpad:prev01")).thenReturn(false);

        assertThatThrownBy(() -> rollbackService.triggerRollback(userId, targetDeploymentId, null))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("was not found");

        verifyNoInteractions(deploymentJobService);
    }

    @Test
    @DisplayName("Should mark rollback audit record SUCCEEDED and FAILED cleanly")
    void shouldUpdateRollbackAuditStatus() {
        UUID rollbackDepId = UUID.randomUUID();
        RollbackRecord record = RollbackRecord.builder()
                .id(UUID.randomUUID())
                .project(project)
                .targetDeployment(targetDeployment)
                .rollbackDeployment(Deployment.builder().id(rollbackDepId).build())
                .dockerImageTag("shipit/syncpad:prev01")
                .status(RollbackStatus.IN_PROGRESS)
                .build();

        when(rollbackRecordRepository.findByRollbackDeploymentId(rollbackDepId)).thenReturn(Optional.of(record));

        rollbackService.markRollbackSucceeded(rollbackDepId);
        assertThat(record.getStatus()).isEqualTo(RollbackStatus.SUCCEEDED);
        assertThat(record.getCompletedAt()).isNotNull();

        rollbackService.markRollbackFailed(rollbackDepId, "Health probe timed out");
        assertThat(record.getStatus()).isEqualTo(RollbackStatus.FAILED);
        assertThat(record.getErrorMessage()).isEqualTo("Health probe timed out");
    }

    @Test
    @DisplayName("Should return rollback history and reject unauthorized project lookup")
    void shouldFetchRollbackHistory() {
        RollbackRecord record = RollbackRecord.builder()
                .id(UUID.randomUUID())
                .project(project)
                .triggeredBy(user)
                .targetDeployment(targetDeployment)
                .rollbackDeployment(Deployment.builder().id(UUID.randomUUID()).build())
                .dockerImageTag("shipit/syncpad:prev01")
                .status(RollbackStatus.SUCCEEDED)
                .reason("Hotfix revert")
                .build();

        when(projectRepository.findByIdAndUserId(projectId, userId)).thenReturn(Optional.of(project));
        when(rollbackRecordRepository.findAllByProjectIdWithDetails(projectId)).thenReturn(List.of(record));

        List<RollbackHistoryResponse> history = rollbackService.getRollbackHistory(userId, projectId);
        assertThat(history).hasSize(1);
        assertThat(history.get(0).getTriggeredByName()).isEqualTo("Rohit Dev");
        assertThat(history.get(0).getStatus()).isEqualTo(RollbackStatus.SUCCEEDED);

        UUID otherProjectId = UUID.randomUUID();
        when(projectRepository.findByIdAndUserId(otherProjectId, userId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> rollbackService.getRollbackHistory(userId, otherProjectId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
