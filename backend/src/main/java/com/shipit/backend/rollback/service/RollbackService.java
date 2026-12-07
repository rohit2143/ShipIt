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
import com.shipit.backend.user.entity.User;
import com.shipit.backend.user.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class RollbackService {

    private static final Set<DeploymentStatus> ACTIVE_DEPLOYMENT_STATUSES = EnumSet.of(
            DeploymentStatus.QUEUED,
            DeploymentStatus.CLONING,
            DeploymentStatus.DETECTING,
            DeploymentStatus.BUILDING,
            DeploymentStatus.STARTING,
            DeploymentStatus.HEALTH_CHECKING
    );

    private final DeploymentRepository deploymentRepository;
    private final ProjectRepository projectRepository;
    private final RollbackRecordRepository rollbackRecordRepository;
    private final UserService userService;
    private final DeploymentJobService deploymentJobService;
    private final DockerContainerService dockerContainerService;

    @Transactional(readOnly = true)
    public List<RollbackCandidateResponse> getRollbackCandidates(UUID userId, UUID projectId) {
        log.debug("Fetching rollback candidates for project: {} user: {}", projectId, userId);

        if (projectRepository.findByIdAndUserId(projectId, userId).isEmpty()) {
            throw new ResourceNotFoundException("Project not found with id: " + projectId);
        }

        List<Deployment> successfulDeployments = deploymentRepository
                .findAllByProjectIdAndStatusOrderByCreatedAtDesc(projectId, DeploymentStatus.SUCCESS);

        Map<String, Boolean> imageCache = new HashMap<>();
        List<RollbackCandidateResponse> candidates = new ArrayList<>();

        for (Deployment d : successfulDeployments) {
            if (d.getDockerImageTag() == null || d.getDockerImageTag().isBlank()) {
                continue;
            }
            boolean imageAvailable = imageCache.computeIfAbsent(
                    d.getDockerImageTag(),
                    dockerContainerService::imageExists
            );
            boolean active = d.getContainerId() != null && !d.getContainerId().isBlank();
            candidates.add(RollbackCandidateResponse.fromDeployment(d, active, imageAvailable));
        }

        return candidates;
    }

    @Transactional
    public DeploymentResponse triggerRollback(UUID userId, UUID targetDeploymentId, TriggerRollbackRequest request) {
        log.info("Triggering rollback to deployment {} by user {}", targetDeploymentId, userId);

        User user = userService.getById(userId);
        Deployment target = deploymentRepository.findByIdAndUserId(targetDeploymentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Deployment not found with id: " + targetDeploymentId));

        Project project = target.getProject();
        if (project.getStatus() != ProjectStatus.ACTIVE) {
            throw new BadRequestException(
                    "Cannot rollback project with status: " + project.getStatus(),
                    "PROJECT_NOT_ACTIVE"
            );
        }

        if (target.getStatus() != DeploymentStatus.SUCCESS) {
            throw new BadRequestException(
                    "Can only rollback to a successful deployment. Target status: " + target.getStatus(),
                    "ROLLBACK_TARGET_NOT_SUCCESS"
            );
        }

        if (target.getDockerImageTag() == null || target.getDockerImageTag().isBlank()) {
            throw new ConflictException(
                    "Target deployment does not have a preserved Docker image tag",
                    "ROLLBACK_IMAGE_MISSING"
            );
        }

        if (target.getContainerId() != null && !target.getContainerId().isBlank()) {
            throw new ConflictException(
                    "Target deployment is already the active running version",
                    "ALREADY_ACTIVE_DEPLOYMENT"
            );
        }

        if (deploymentRepository.existsByProjectIdAndStatusIn(project.getId(), ACTIVE_DEPLOYMENT_STATUSES)) {
            throw new ConflictException(
                    "A deployment or rollback is already in progress for this project",
                    "DEPLOYMENT_IN_PROGRESS"
            );
        }

        if (!dockerContainerService.imageExists(target.getDockerImageTag())) {
            throw new ConflictException(
                    "Preserved Docker image '" + target.getDockerImageTag() + "' was not found on the host daemon",
                    "ROLLBACK_IMAGE_NOT_FOUND"
            );
        }

        UUID previousDeploymentId = deploymentRepository
                .findTopByProjectIdAndContainerIdIsNotNullOrderByCreatedAtDesc(project.getId())
                .map(Deployment::getId)
                .orElse(null);

        String shortTargetId = target.getId().toString().substring(0, 8);
        String reason = (request != null && request.getReason() != null && !request.getReason().isBlank())
                ? request.getReason().trim()
                : null;

        String rollbackMessage = reason != null
                ? "Rollback to DEP-" + shortTargetId + ": " + reason
                : "Rollback to DEP-" + shortTargetId;
        if (rollbackMessage.length() > 1000) {
            rollbackMessage = rollbackMessage.substring(0, 1000);
        }

        Deployment rollbackDeployment = Deployment.builder()
                .project(project)
                .status(DeploymentStatus.QUEUED)
                .trigger(DeploymentTrigger.ROLLBACK)
                .rollbackFromDeploymentId(target.getId())
                .dockerImageTag(target.getDockerImageTag())
                .commitBranch(target.getCommitBranch())
                .commitSha(target.getCommitSha())
                .commitMessage(rollbackMessage)
                .commitAuthor(user.getName() != null ? user.getName() : user.getEmail())
                .queuedAt(Instant.now())
                .build();

        Deployment savedRollbackDeployment = deploymentRepository.save(rollbackDeployment);

        RollbackRecord record = RollbackRecord.builder()
                .project(project)
                .triggeredBy(user)
                .targetDeployment(target)
                .rollbackDeployment(savedRollbackDeployment)
                .previousDeploymentId(previousDeploymentId)
                .dockerImageTag(target.getDockerImageTag())
                .status(RollbackStatus.IN_PROGRESS)
                .reason(reason)
                .build();
        rollbackRecordRepository.save(record);

        deploymentJobService.createJob(savedRollbackDeployment, JobType.ROLLBACK, 1);

        log.info("Enqueued rollback deployment {} targeting {} (image {}) for project {}",
                savedRollbackDeployment.getId(), target.getId(), target.getDockerImageTag(), project.getId());

        return DeploymentResponse.fromEntity(savedRollbackDeployment);
    }

    @Transactional(readOnly = true)
    public List<RollbackHistoryResponse> getRollbackHistory(UUID userId, UUID projectId) {
        log.debug("Fetching rollback history for project: {} user: {}", projectId, userId);

        if (projectRepository.findByIdAndUserId(projectId, userId).isEmpty()) {
            throw new ResourceNotFoundException("Project not found with id: " + projectId);
        }

        return rollbackRecordRepository.findAllByProjectIdWithDetails(projectId).stream()
                .map(RollbackHistoryResponse::fromEntity)
                .toList();
    }

    @Transactional
    public void markRollbackSucceeded(UUID rollbackDeploymentId) {
        if (rollbackDeploymentId == null) {
            return;
        }
        rollbackRecordRepository.findByRollbackDeploymentId(rollbackDeploymentId).ifPresent(record -> {
            record.markSucceeded();
            rollbackRecordRepository.save(record);
            log.info("Recorded SUCCEEDED rollback audit record {} for deployment {}",
                    record.getId(), rollbackDeploymentId);
        });
    }

    @Transactional
    public void markRollbackFailed(UUID rollbackDeploymentId, String errorMessage) {
        if (rollbackDeploymentId == null) {
            return;
        }
        rollbackRecordRepository.findByRollbackDeploymentId(rollbackDeploymentId).ifPresent(record -> {
            record.markFailed(errorMessage);
            rollbackRecordRepository.save(record);
            log.warn("Recorded FAILED rollback audit record {} for deployment {}: {}",
                    record.getId(), rollbackDeploymentId, errorMessage);
        });
    }
}
