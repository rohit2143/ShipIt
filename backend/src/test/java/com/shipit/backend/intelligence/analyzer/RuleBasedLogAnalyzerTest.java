package com.shipit.backend.intelligence.analyzer;

import com.shipit.backend.build.logging.LogSource;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.model.ConfidenceLevel;
import com.shipit.backend.intelligence.model.FailureCategory;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.entity.DeploymentStage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class RuleBasedLogAnalyzerTest {

    private RuleBasedLogAnalyzer analyzer;
    private Deployment failedDeployment;

    @BeforeEach
    void setUp() {
        analyzer = new RuleBasedLogAnalyzer();
        failedDeployment = Deployment.builder()
                .id(UUID.randomUUID())
                .status(DeploymentStatus.FAILED)
                .queuedAt(Instant.now())
                .finishedAt(Instant.now())
                .build();
    }

    @Test
    @DisplayName("Should detect loopback binding and port mismatch on Vite/Node dev server timeout")
    void shouldDetectLoopbackBindOnViteTimeout() {
        failedDeployment.setErrorMessage("Health check timed out after 120s at http://localhost:10000/");

        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.HEALTH_CHECKING, LogSource.SYSTEM,
                        "Health check timed out after 120s for container 'abc' at http://localhost:10000/."),
                log(2, DeploymentStage.HEALTH_CHECKING, LogSource.STDOUT,
                        "➜  Local:   http://127.0.0.1:5173/"),
                log(3, DeploymentStage.HEALTH_CHECKING, LogSource.STDOUT,
                        "➜  Network: use --host to expose")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.isFailureDetected()).isTrue();
        assertThat(result.getCategory()).isEqualTo(FailureCategory.LOOPBACK_BIND_OR_PORT_MISMATCH);
        assertThat(result.getConfidence()).isEqualTo(ConfidenceLevel.HIGH);
        assertThat(result.getFailureStage()).isEqualTo("HEALTH_CHECKING");
        assertThat(result.getEvidence()).hasSize(2);
        assertThat(result.getSuggestedFixes()).isNotEmpty();
    }

    @Test
    @DisplayName("Should detect PostgreSQL connection refused during container startup")
    void shouldDetectDatabaseConnectionFailure() {
        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.HEALTH_CHECKING, LogSource.STDOUT,
                        "org.postgresql.util.PSQLException: Connection to localhost:5432 refused."),
                log(2, DeploymentStage.HEALTH_CHECKING, LogSource.SYSTEM,
                        "Health check timed out after 120s.")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.getCategory()).isEqualTo(FailureCategory.DATABASE_CONNECTIVITY);
        assertThat(result.getConfidence()).isEqualTo(ConfidenceLevel.HIGH);
        assertThat(result.getEvidence()).extracting(e -> e.getLine())
                .anyMatch(line -> line.contains("localhost:5432 refused"));
    }

    @Test
    @DisplayName("Should detect Maven compilation error during BUILDING stage")
    void shouldDetectMavenCompileFailure() {
        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.BUILDING, LogSource.STDOUT,
                        "[ERROR] COMPILATION ERROR :"),
                log(2, DeploymentStage.BUILDING, LogSource.STDOUT,
                        "[ERROR] /build/src/App.java:[12,5] cannot find symbol")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.getCategory()).isEqualTo(FailureCategory.MAVEN_BUILD_FAILURE);
        assertThat(result.getFailureStage()).isEqualTo("BUILDING");
        assertThat(result.getEvidence()).hasSize(2);
    }

    @Test
    @DisplayName("Should detect unsupported project layout during DETECTING stage")
    void shouldDetectUnsupportedProjectLayout() {
        failedDeployment.setErrorMessage("Unsupported project layout: no pom.xml or Dockerfile detected in /");
        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.DETECTING, LogSource.STDERR,
                        "Unsupported project layout: no Dockerfile, pom.xml, or package.json detected in /")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.getCategory()).isEqualTo(FailureCategory.PROJECT_DETECTION_FAILURE);
        assertThat(result.getFailureStage()).isEqualTo("DETECTING");
    }

    @Test
    @DisplayName("Should detect missing environment variable placeholder")
    void shouldDetectMissingEnvVar() {
        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.HEALTH_CHECKING, LogSource.STDOUT,
                        "Could not resolve placeholder 'DB_PASSWORD' in value \"${DB_PASSWORD}\"")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.getCategory()).isEqualTo(FailureCategory.MISSING_ENV_VAR);
        assertThat(result.getConfidence()).isEqualTo(ConfidenceLevel.HIGH);
    }

    @Test
    @DisplayName("Should return honest low-confidence fallback when no rule matches without inventing evidence")
    void shouldReturnHonestFallbackForUnknownFailure() {
        failedDeployment.setErrorMessage("Unexpected custom script failure code 42");
        List<DeploymentLog> logs = List.of(
                log(1, DeploymentStage.BUILDING, LogSource.STDERR, "Custom script error: code 42")
        );

        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, logs);

        assertThat(result.isFailureDetected()).isTrue();
        assertThat(result.getCategory()).isEqualTo(FailureCategory.UNKNOWN_FAILURE);
        assertThat(result.getConfidence()).isEqualTo(ConfidenceLevel.LOW);
        assertThat(result.getEvidence()).extracting(e -> e.getLine())
                .containsExactly("Custom script error: code 42", "Unexpected custom script failure code 42");
    }

    @Test
    @DisplayName("Should report no failure detected for SUCCESS deployment")
    void shouldReportNoFailureForSuccessDeployment() {
        failedDeployment.setStatus(DeploymentStatus.SUCCESS);
        DeploymentDiagnosisResponse result = analyzer.analyze(failedDeployment, List.of());

        assertThat(result.isFailureDetected()).isFalse();
        assertThat(result.getCategory()).isEqualTo(FailureCategory.NONE);
    }

    private DeploymentLog log(long seq, DeploymentStage stage, LogSource source, String message) {
        return DeploymentLog.builder()
                .sequenceNumber(seq)
                .stage(stage)
                .source(source)
                .message(message)
                .timestamp(Instant.now())
                .build();
    }
}
