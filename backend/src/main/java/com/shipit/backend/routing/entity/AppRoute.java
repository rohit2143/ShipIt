package com.shipit.backend.routing.entity;

import com.shipit.backend.common.entity.BaseEntity;
import com.shipit.backend.project.entity.Project;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "app_routes",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_app_routes_project_id", columnNames = {"project_id"}),
                @UniqueConstraint(name = "uk_app_routes_app_identifier", columnNames = {"app_identifier"}),
                @UniqueConstraint(name = "uk_app_routes_subdomain", columnNames = {"subdomain"})
        },
        indexes = {
                @Index(name = "idx_app_routes_active", columnList = "active")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppRoute extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Project project;

    @Column(name = "app_identifier", nullable = false, length = 80)
    private String appIdentifier;

    @Column(name = "subdomain", nullable = false, length = 255)
    private String subdomain;

    @Column(name = "target_port")
    private Integer targetPort;

    @Column(name = "active_deployment_id")
    private UUID activeDeploymentId;

    @Column(name = "container_id", length = 100)
    private String containerId;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = false;

    @Builder.Default
    @Column(name = "https_enabled", nullable = false)
    private boolean httpsEnabled = false;

    @Column(name = "nginx_config_path", length = 500)
    private String nginxConfigPath;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;
}
