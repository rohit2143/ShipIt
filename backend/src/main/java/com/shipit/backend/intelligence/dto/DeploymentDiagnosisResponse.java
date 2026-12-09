package com.shipit.backend.intelligence.dto;

import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.intelligence.model.ConfidenceLevel;
import com.shipit.backend.intelligence.model.FailureCategory;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeploymentDiagnosisResponse {

    private UUID deploymentId;
    private DeploymentStatus deploymentStatus;
    private boolean failureDetected;
    private FailureCategory category;
    private ConfidenceLevel confidence;
    private String failureStage;
    private String title;
    private String summary;
    private List<String> confirmedFacts;
    private List<String> likelyCauses;
    private List<String> possibleExplanations;
    private List<String> suggestedFixes;
    private List<DiagnosisEvidence> evidence;
    private int analyzedLogLines;
    private Instant analyzedAt;
    private LlmExplanation aiExplanation;
}
