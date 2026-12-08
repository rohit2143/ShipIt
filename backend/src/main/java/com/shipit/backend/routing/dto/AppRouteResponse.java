package com.shipit.backend.routing.dto;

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
public class AppRouteResponse {

    private UUID id;
    private UUID projectId;
    private String projectName;
    private String appIdentifier;
    private String subdomain;
    private String subdomainUrl;
    private String proxyUrl;
    private String directUrl;
    private Integer targetPort;
    private UUID activeDeploymentId;
    private String containerId;
    private boolean active;
    private boolean httpsEnabled;
    private String nginxConfigPath;
    private String nginxConfigPreview;
    private Instant lastSyncedAt;
    private Instant createdAt;
    private Instant updatedAt;
}
