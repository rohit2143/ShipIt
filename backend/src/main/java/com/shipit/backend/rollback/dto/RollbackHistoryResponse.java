package com.shipit.backend.rollback.dto;

import com.shipit.backend.rollback.entity.RollbackRecord;
import com.shipit.backend.rollback.entity.RollbackStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RollbackHistoryResponse {

    private UUID id;
    private UUID projectId;
    private UUID targetDeploymentId;
    private UUID rollbackDeploymentId;
    private UUID previousDeploymentId;
    private String targetCommitBranch;
    private String targetCommitSha;
    private String dockerImageTag;
    private RollbackStatus status;
    private String reason;
    private String errorMessage;
    private String triggeredByName;
    private Instant createdAt;
    private Instant completedAt;

    public static RollbackHistoryResponse fromEntity(RollbackRecord record) {
        String triggeredByName = null;
        if (record.getTriggeredBy() != null) {
            triggeredByName = record.getTriggeredBy().getName() != null
                    ? record.getTriggeredBy().getName()
                    : record.getTriggeredBy().getEmail();
        }

        return RollbackHistoryResponse.builder()
                .id(record.getId())
                .projectId(record.getProject() != null ? record.getProject().getId() : null)
                .targetDeploymentId(record.getTargetDeployment() != null ? record.getTargetDeployment().getId() : null)
                .rollbackDeploymentId(record.getRollbackDeployment() != null ? record.getRollbackDeployment().getId() : null)
                .previousDeploymentId(record.getPreviousDeploymentId())
                .targetCommitBranch(record.getTargetDeployment() != null ? record.getTargetDeployment().getCommitBranch() : null)
                .targetCommitSha(record.getTargetDeployment() != null ? record.getTargetDeployment().getCommitSha() : null)
                .dockerImageTag(record.getDockerImageTag())
                .status(record.getStatus())
                .reason(record.getReason())
                .errorMessage(record.getErrorMessage())
                .triggeredByName(triggeredByName)
                .createdAt(record.getCreatedAt())
                .completedAt(record.getCompletedAt())
                .build();
    }
}
