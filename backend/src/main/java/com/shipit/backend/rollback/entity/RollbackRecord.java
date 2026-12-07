package com.shipit.backend.rollback.entity;

import com.shipit.backend.common.entity.BaseEntity;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.project.entity.Project;
import com.shipit.backend.user.entity.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "rollback_history",
        indexes = {
                @Index(name = "idx_rollback_history_project_created", columnList = "project_id, created_at"),
                @Index(name = "idx_rollback_history_rollback_dep", columnList = "rollback_deployment_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RollbackRecord extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "triggered_by_user_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private User triggeredBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "target_deployment_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Deployment targetDeployment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rollback_deployment_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Deployment rollbackDeployment;

    @Column(name = "previous_deployment_id")
    private UUID previousDeploymentId;

    @Column(name = "docker_image_tag", nullable = false, length = 255)
    private String dockerImageTag;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private RollbackStatus status = RollbackStatus.IN_PROGRESS;

    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "completed_at")
    private Instant completedAt;

    public void markSucceeded() {
        this.status = RollbackStatus.SUCCEEDED;
        this.completedAt = Instant.now();
        this.errorMessage = null;
    }

    public void markFailed(String errorMessage) {
        this.status = RollbackStatus.FAILED;
        this.completedAt = Instant.now();
        this.errorMessage = errorMessage != null && errorMessage.length() > 1000
                ? errorMessage.substring(0, 1000)
                : errorMessage;
    }
}
