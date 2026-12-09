package com.shipit.backend.intelligence.service;

import com.shipit.backend.common.exception.ResourceNotFoundException;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.repository.DeploymentRepository;
import com.shipit.backend.intelligence.analyzer.RuleBasedLogAnalyzer;
import com.shipit.backend.intelligence.config.IntelligenceProperties;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.dto.LlmExplanation;
import com.shipit.backend.intelligence.llm.LlmExplanationService;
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
    private final LlmExplanationService llmExplanationService;
    private final IntelligenceProperties intelligenceProperties;

    @Transactional(readOnly = true)
    public DeploymentDiagnosisResponse diagnoseDeployment(UUID userId, UUID deploymentId) {
        return diagnoseDeployment(userId, deploymentId, false);
    }

    @Transactional(readOnly = true)
    public DeploymentDiagnosisResponse diagnoseDeployment(UUID userId, UUID deploymentId, boolean includeAi) {
        log.debug("Running Deployment Doctor diagnosis for deployment {} user {} (includeAi={})",
                deploymentId, userId, includeAi);

        Deployment deployment = deploymentRepository.findByIdAndUserId(deploymentId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Deployment not found with id: " + deploymentId));

        List<DeploymentLog> logs = deploymentLogRepository.findByDeploymentIdOrderBySequenceNumberAsc(deploymentId);
        DeploymentDiagnosisResponse baseline = logAnalyzer.analyze(deployment, logs);

        boolean shouldExplainWithAi = baseline.isFailureDetected() && llmExplanationService != null
                && (includeAi || (intelligenceProperties != null
                && intelligenceProperties.isEnabled()
                && intelligenceProperties.isAutoEnhance()));

        if (!shouldExplainWithAi) {
            return baseline;
        }

        LlmExplanation aiExplanation;
        try {
            aiExplanation = llmExplanationService.explain(baseline, logs);
        } catch (Exception ex) {
            log.warn("Optional LLM explanation layer failed safely for deployment {}: {}", deploymentId, ex.getMessage());
            return baseline;
        }

        return DeploymentDiagnosisResponse.builder()
                .deploymentId(baseline.getDeploymentId())
                .deploymentStatus(baseline.getDeploymentStatus())
                .failureDetected(baseline.isFailureDetected())
                .category(baseline.getCategory())
                .confidence(baseline.getConfidence())
                .failureStage(baseline.getFailureStage())
                .title(baseline.getTitle())
                .summary(baseline.getSummary())
                .confirmedFacts(baseline.getConfirmedFacts())
                .likelyCauses(baseline.getLikelyCauses())
                .possibleExplanations(baseline.getPossibleExplanations())
                .suggestedFixes(baseline.getSuggestedFixes())
                .evidence(baseline.getEvidence())
                .analyzedLogLines(baseline.getAnalyzedLogLines())
                .analyzedAt(baseline.getAnalyzedAt())
                .aiExplanation(aiExplanation)
                .build();
    }
}
