package com.shipit.backend.intelligence.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.response.ApiResponse;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.service.DeploymentDoctorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Slf4j
@RestController
@RequiredArgsConstructor
public class DeploymentDoctorController {

    private final DeploymentDoctorService doctorService;

    @GetMapping("/api/v1/deployments/{deploymentId}/diagnosis")
    public ResponseEntity<ApiResponse<DeploymentDiagnosisResponse>> diagnoseDeployment(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID deploymentId
    ) {
        log.debug("Received Deployment Doctor request for deployment {} by user {}",
                deploymentId, currentUser.getId());
        DeploymentDiagnosisResponse response = doctorService.diagnoseDeployment(currentUser.getId(), deploymentId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
