package com.shipit.backend.rollback.controller;

import com.shipit.backend.auth.security.UserPrincipal;
import com.shipit.backend.common.response.ApiResponse;
import com.shipit.backend.deployment.dto.DeploymentResponse;
import com.shipit.backend.rollback.dto.RollbackCandidateResponse;
import com.shipit.backend.rollback.dto.RollbackHistoryResponse;
import com.shipit.backend.rollback.dto.TriggerRollbackRequest;
import com.shipit.backend.rollback.service.RollbackService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequiredArgsConstructor
public class RollbackController {

    private final RollbackService rollbackService;

    @GetMapping("/api/v1/projects/{projectId}/rollbacks/candidates")
    public ResponseEntity<ApiResponse<List<RollbackCandidateResponse>>> getRollbackCandidates(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId
    ) {
        log.debug("Received request to list rollback candidates for project {} by user {}",
                projectId, currentUser.getId());
        List<RollbackCandidateResponse> candidates = rollbackService.getRollbackCandidates(currentUser.getId(), projectId);
        return ResponseEntity.ok(ApiResponse.success(candidates));
    }

    @GetMapping("/api/v1/projects/{projectId}/rollbacks")
    public ResponseEntity<ApiResponse<List<RollbackHistoryResponse>>> getRollbackHistory(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID projectId
    ) {
        log.debug("Received request to list rollback history for project {} by user {}",
                projectId, currentUser.getId());
        List<RollbackHistoryResponse> history = rollbackService.getRollbackHistory(currentUser.getId(), projectId);
        return ResponseEntity.ok(ApiResponse.success(history));
    }

    @PostMapping("/api/v1/deployments/{deploymentId}/rollback")
    public ResponseEntity<ApiResponse<DeploymentResponse>> triggerRollback(
            @AuthenticationPrincipal UserPrincipal currentUser,
            @PathVariable UUID deploymentId,
            @Valid @RequestBody(required = false) TriggerRollbackRequest request
    ) {
        log.info("Received rollback request targeting deployment {} by user {}",
                deploymentId, currentUser.getId());
        DeploymentResponse response = rollbackService.triggerRollback(currentUser.getId(), deploymentId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Rollback initiated successfully", response));
    }
}
