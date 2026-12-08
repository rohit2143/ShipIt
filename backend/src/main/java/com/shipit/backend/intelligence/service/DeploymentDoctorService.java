package com.shipit.backend.intelligence.service;

import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.repository.DeploymentRepository;
import com.shipit.backend.intelligence.analyzer.RuleBasedLogAnalyzer;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.repository.DeploymentLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * ShipIt Intelligence / Deployment Doctor service.
 * Strictly isolated from core deployment execution paths.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeploymentDoctorService {

    private final DeploymentRepository deploymentRepository;
    private final DeploymentLogRepository deploymentLogRepository;
    private final RuleBasedLogAnalyzer logAnalyzer;

    @Transactional(readOnly = true)
    public DeploymentDiagnosisResponse diagnoseDeployment(UUID userId, UUID deploymentId) {
        log.debug("Running Deployment Doctor diagnosis for deployment {} user {}", deploymentId, userId);

        Deployment deployment = deploymentRepository.findByIdAndUserId(deploymentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Deployment not found with id: " + deploymentId));

        List<DeploymentLog> logs = deploymentLogRepository.findByDeploymentIdOrderBySequenceNumberAsc(deploymentId);
        return logAnalyzer.analyze(deployment, logs);
    }
}
