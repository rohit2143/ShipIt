package com.shipit.backend.rollback.dto;

import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentTrigger;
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
public class RollbackCandidateResponse {

    private UUID deploymentId;
    private DeploymentTrigger trigger;
    private String commitSha;
    private String commitBranch;
    private String commitMessage;
    private String commitAuthor;
    private String dockerImageTag;
    private boolean active;
    private boolean imageAvailable;
    private boolean eligible;
    private Instant createdAt;
    private Instant finishedAt;

    public static RollbackCandidateResponse fromDeployment(
            Deployment deployment,
            boolean active,
            boolean imageAvailable
    ) {
        return RollbackCandidateResponse.builder()
                .deploymentId(deployment.getId())
                .trigger(deployment.getTrigger())
                .commitSha(deployment.getCommitSha())
                .commitBranch(deployment.getCommitBranch())
                .commitMessage(deployment.getCommitMessage())
                .commitAuthor(deployment.getCommitAuthor())
                .dockerImageTag(deployment.getDockerImageTag())
                .active(active)
                .imageAvailable(imageAvailable)
                .eligible(imageAvailable && !active)
                .createdAt(deployment.getCreatedAt())
                .finishedAt(deployment.getFinishedAt())
                .build();
    }
}
