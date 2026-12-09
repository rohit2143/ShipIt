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
import org.springframework.web.bind.annotation.RequestParam;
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
            @PathVariable UUID deploymentId,
            @RequestParam(defaultValue = "false") boolean includeAi
    ) {
        log.debug("Received Deployment Doctor request for deployment {} by user {} (includeAi={})",
                deploymentId, currentUser.getId(), includeAi);
        DeploymentDiagnosisResponse response = includeAi
                ? doctorService.diagnoseDeployment(currentUser.getId(), deploymentId, true)
                : doctorService.diagnoseDeployment(currentUser.getId(), deploymentId);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
