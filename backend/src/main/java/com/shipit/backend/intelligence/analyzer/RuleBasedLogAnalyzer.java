package com.shipit.backend.intelligence.analyzer;

import com.shipit.backend.build.logging.LogSource;
import com.shipit.backend.deployment.entity.Deployment;
import com.shipit.backend.deployment.entity.DeploymentStatus;
import com.shipit.backend.intelligence.dto.DeploymentDiagnosisResponse;
import com.shipit.backend.intelligence.dto.DiagnosisEvidence;
import com.shipit.backend.intelligence.model.ConfidenceLevel;
import com.shipit.backend.intelligence.model.FailureCategory;
import com.shipit.backend.log.entity.DeploymentLog;
import com.shipit.backend.log.entity.DeploymentStage;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Deterministic, rule-based log analyzer for ShipIt Intelligence / Deployment Doctor.
 * Strictly separates verified log evidence from likely causes, possible explanations,
 * and suggested corrective actions without relying on external LLM APIs.
 */
@Component
public class RuleBasedLogAnalyzer {

    private static final int MAX_EVIDENCE_LINES = 8;

    private record DiagnosticRule(
            FailureCategory category,
            ConfidenceLevel confidence,
            String defaultStage,
            String title,
            String summary,
            Pattern pattern,
            List<String> likelyCauses,
            List<String> possibleExplanations,
            List<String> suggestedFixes
    ) {}

    private static final List<DiagnosticRule> RULES = List.of(
            new DiagnosticRule(
                    FailureCategory.LOOPBACK_BIND_OR_PORT_MISMATCH,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.HEALTH_CHECKING.name(),
                    "Container app bound to loopback (127.0.0.1) or mismatched port",
                    "The application inside the container appears to listen only on loopback (127.0.0.1 / localhost) or on a different port than Docker exposed.",
                    Pattern.compile("127\\.0\\.0\\.1:\\d+|use --host to expose|localhost:\\d+/.*ready in", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "A dev server (such as Vite) started bound strictly to 127.0.0.1 inside the container instead of 0.0.0.0.",
                            "The container EXPOSE port mapped by Docker does not match the port the process actually opened."
                    ),
                    List.of(
                            "A custom Dockerfile CMD runs a local dev server (e.g. 'npm run dev') rather than binding 0.0.0.0 or serving a production build.",
                            "The application ignored the injected PORT environment variable and defaulted to its framework port (e.g. 5173)."
                    ),
                    List.of(
                            "Bind the server to all interfaces (0.0.0.0) and listen on the port declared in EXPOSE / $PORT (for Vite: 'vite --host 0.0.0.0 --port <PORT>').",
                            "Prefer a production build served on 0.0.0.0 (or remove the custom Dockerfile on React/Vite apps so ShipIt generates an Nginx production Dockerfile)."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.DATABASE_CONNECTIVITY,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.HEALTH_CHECKING.name(),
                    "Database connection failed during container startup",
                    "Application startup logs show a failure connecting to a database host or authenticating datasource credentials.",
                    Pattern.compile("PSQLException|Communications link failure|MongoServerSelectionError|MongooseServerSelectionError|could not connect to server|Connection refused.*(5432|3306|27017|6379)|Connection to localhost:(5432|3306|27017|6379) refused|ECONNREFUSED.*(5432|3306|27017|6379)|Access denied for user", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "The configured database host, port, or credentials are unreachable from inside the container network.",
                            "The application attempted to connect to localhost inside the container instead of a reachable database host."
                    ),
                    List.of(
                            "Inside Docker, 'localhost' refers to the application container itself, not the host machine or another database container.",
                            "Required DB_URL, DB_USERNAME, or DB_PASSWORD environment variables may be unset or outdated."
                    ),
                    List.of(
                            "Verify DB host, port, username, and password under ShipIt Environment Variables.",
                            "Avoid pointing container datasource URLs to 'localhost' unless running on the same network namespace; use a reachable network hostname or host gateway."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.MISSING_ENV_VAR,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.STARTING.name(),
                    "Missing required environment variable or configuration placeholder",
                    "Runtime startup failed because an expected configuration key or environment variable was unresolved or empty.",
                    Pattern.compile("PlaceholderResolutionException|Could not resolve placeholder|IllegalArgumentException: Could not resolve|Missing required environment variable|Environment variable .* is not set|KeyError:|Invalid JWT|secret.*must not be null|OPENAI_API_KEY|DATABASE_URL.*undefined", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "An environment variable referenced by the application at startup is missing from the project's ShipIt Environment vault."
                    ),
                    List.of(
                            "The variable key name may differ slightly in casing or spelling from what the codebase expects.",
                            "A newly introduced configuration property was pushed without adding it under Environment."
                    ),
                    List.of(
                            "Inspect the exact missing key name in the log evidence lines below.",
                            "Add the variable under ShipIt → Environment (or import your .env file) and trigger Re-deploy."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.CONTAINER_OOM_OR_CRASH,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.STARTING.name(),
                    "Container terminated due to memory limit, port conflict, or fatal crash",
                    "Container runtime logs indicate an out-of-memory kill (OOM/exit 137), port binding conflict, or fatal process termination.",
                    Pattern.compile("OutOfMemoryError|Java heap space|Reached heap limit|exit code 137|ExitCode.*137|OOMKilled|Address already in use|Port \\d+ was already in use|container .* exited unexpectedly", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "The process exceeded the container memory limit (512 MB default) or crashed immediately on startup.",
                            "Multiple listeners inside the container attempted to bind the same port."
                    ),
                    List.of(
                            "Large JVM or Node builds/runtimes without heap caps can exceed the 512m cgroup memory ceiling.",
                            "A start script may be spawning conflicting background processes on the same port."
                    ),
                    List.of(
                            "Check memory usage patterns and set explicit runtime limits (e.g. JAVA_TOOL_OPTIONS=-Xmx384m or NODE_OPTIONS=--max-old-space-size=384) via Environment Variables.",
                            "Inspect Container Logs to verify why the entrypoint process exited non-zero."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.MAVEN_BUILD_FAILURE,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.BUILDING.name(),
                    "Maven compilation or dependency resolution failed",
                    "The Maven build stage encountered Java compilation errors, missing symbols, or dependency/POM failures.",
                    Pattern.compile("\\[ERROR\\] COMPILATION ERROR|maven-compiler-plugin|Non-resolvable parent POM|cannot find symbol|package [\\w.]+ does not exist|mvn .* failed|BUILD FAILURE", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "Source code in the target branch failed to compile with Maven under JDK 21.",
                            "A dependency or parent POM could not be resolved during the Docker build."
                    ),
                    List.of(
                            "Recent commits on this branch may contain syntax/type errors or rely on a different Java version.",
                            "Private Maven repositories or missing local artifacts were referenced without credentials."
                    ),
                    List.of(
                            "Review the compiler error line in the log evidence and run 'mvn clean package -DskipTests' locally to reproduce.",
                            "Push a compiling commit or use Rollback to restore the last successful version."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.NODE_BUILD_FAILURE,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.BUILDING.name(),
                    "Node.js / frontend package install or build failed",
                    "The Node/npm/pnpm/yarn build stage exited with an install, TypeScript, or bundler error.",
                    Pattern.compile("npm ERR!|npm error|ERR_PNPM_|ERESOLVE unable to resolve|error TS\\d+:|Cannot find module '|vite build.*error|Rollup failed to resolve", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "Dependency installation (npm/pnpm/yarn) or the build script ('tsc' / 'vite build') failed inside the Docker builder stage."
                    ),
                    List.of(
                            "Lockfile and package.json may be out of sync, causing 'npm ci' or frozen-lockfile installs to fail.",
                            "TypeScript strict checks or case-sensitive Linux file imports failed inside Alpine Linux."
                    ),
                    List.of(
                            "Verify file import casing matches exact disk filenames (Linux Docker builds are case-sensitive unlike Windows/macOS).",
                            "Run install and build commands locally, update your lockfile if needed, and push a fix."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.DOCKER_BUILD_FAILURE,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.BUILDING.name(),
                    "Docker image build step failed",
                    "Docker failed while executing an instruction inside the Dockerfile.",
                    Pattern.compile("ERROR: failed to solve|executor failed running|COPY failed:|pull access denied|Dockerfile.*parse error|returned a non-zero code: \\d+", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "A command or COPY instruction inside the Dockerfile failed during image assembly."
                    ),
                    List.of(
                            "A referenced path in COPY/ADD does not exist relative to the build context or Root Directory.",
                            "The base image name or tag in FROM could not be pulled or is private."
                    ),
                    List.of(
                            "Verify the configured Root Directory under Settings matches the folder expected by your Dockerfile.",
                            "Inspect the failing Dockerfile instruction shown in the evidence lines and test 'docker build' locally."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.PROJECT_DETECTION_FAILURE,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.DETECTING.name(),
                    "Project layout or Root Directory could not be detected",
                    "ShipIt could not find a Dockerfile, pom.xml, or package.json at the configured Root Directory.",
                    Pattern.compile("Unsupported project layout|UNSUPPORTED_PROJECT_TYPE|ROOT_DIRECTORY_NOT_FOUND|INVALID_ROOT_DIRECTORY|no pom\\.xml or Dockerfile|no Dockerfile, pom\\.xml, or package\\.json", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "The project Root Directory does not contain a supported build descriptor (Dockerfile, pom.xml, or package.json)."
                    ),
                    List.of(
                            "This repository may be a monorepo (e.g. code lives in /backend or /frontend) while Root Directory is set to '/'."
                    ),
                    List.of(
                            "Open ShipIt → Settings and set Root Directory to the subfolder containing Dockerfile, pom.xml, or package.json.",
                            "Save settings and trigger Re-deploy."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.GIT_CLONE_FAILURE,
                    ConfidenceLevel.HIGH,
                    DeploymentStage.CLONING.name(),
                    "Git repository clone or branch checkout failed",
                    "ShipIt could not clone the GitHub repository or check out the configured branch.",
                    Pattern.compile("GIT_CLONE_FAILED|GIT_CHECKOUT_FAILED|Remote branch .* not found|Repository not found|Authentication failed for|could not read Username|fatal: unable to access", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "The configured branch does not exist on the remote repository, or the GitHub App installation no longer has access."
                    ),
                    List.of(
                            "The default branch may have been renamed (e.g. master vs main) or the repository permissions were revoked on GitHub."
                    ),
                    List.of(
                            "Verify the Deployment Branch in ShipIt → Settings matches an existing branch on GitHub.",
                            "Confirm the ShipIt GitHub App installation still has access to this repository."
                    )
            ),
            new DiagnosticRule(
                    FailureCategory.HEALTH_CHECK_TIMEOUT,
                    ConfidenceLevel.MEDIUM,
                    DeploymentStage.HEALTH_CHECKING.name(),
                    "Application readiness probe timed out",
                    "The container started, but HTTP health probes on the allocated host port never returned a healthy response before the timeout expired.",
                    Pattern.compile("Health check timed out|HEALTH_CHECK_TIMEOUT|readiness probe.*failed|Connection reset by peer|Connection refused.*localhost:\\d+", Pattern.CASE_INSENSITIVE),
                    List.of(
                            "The application inside the container did not become ready on the expected HTTP port within the 120s health check window."
                    ),
                    List.of(
                            "The application may still be initializing slowly, listening on a non-matching container port, or crashing right after startup.",
                            "The app may not respond with 2xx/3xx/4xx on '/' or the configured health-check path."
                    ),
                    List.of(
                            "Verify your server listens on 0.0.0.0 and uses the injected $PORT (or matches the Dockerfile EXPOSE port).",
                            "Inspect the container stdout lines below the timeout message to confirm what port and address the app actually bound to."
                    )
            )
    );

    public DeploymentDiagnosisResponse analyze(Deployment deployment, List<DeploymentLog> logs) {
        if (deployment == null) {
            throw new IllegalArgumentException("Deployment must not be null");
        }

        List<DeploymentLog> safeLogs = logs != null ? logs : List.of();
        if (deployment.getStatus() == DeploymentStatus.SUCCESS) {
            return DeploymentDiagnosisResponse.builder()
                    .deploymentId(deployment.getId())
                    .deploymentStatus(deployment.getStatus())
                    .failureDetected(false)
                    .category(FailureCategory.NONE)
                    .confidence(ConfidenceLevel.HIGH)
                    .failureStage("NONE")
                    .title("Deployment succeeded cleanly")
                    .summary("No failure detected. This deployment passed build and readiness verification.")
                    .confirmedFacts(List.of(
                            "Deployment finished with status SUCCESS.",
                            "Analyzed " + safeLogs.size() + " persisted log entries."
                    ))
                    .likelyCauses(List.of())
                    .possibleExplanations(List.of())
                    .suggestedFixes(List.of())
                    .evidence(List.of())
                    .analyzedLogLines(safeLogs.size())
                    .analyzedAt(Instant.now())
                    .build();
        }

        if (deployment.getStatus() != DeploymentStatus.FAILED) {
            return DeploymentDiagnosisResponse.builder()
                    .deploymentId(deployment.getId())
                    .deploymentStatus(deployment.getStatus())
                    .failureDetected(false)
                    .category(FailureCategory.NONE)
                    .confidence(ConfidenceLevel.LOW)
                    .failureStage(deployment.getStatus().name())
                    .title("Deployment has not failed (" + deployment.getStatus() + ")")
                    .summary("Diagnostics are generated when a deployment enters FAILED status.")
                    .confirmedFacts(List.of("Current deployment status is " + deployment.getStatus() + "."))
                    .likelyCauses(List.of())
                    .possibleExplanations(List.of())
                    .suggestedFixes(List.of())
                    .evidence(List.of())
                    .analyzedLogLines(safeLogs.size())
                    .analyzedAt(Instant.now())
                    .build();
        }

        List<DiagnosisEvidence> allLines = collectSearchableLines(deployment, safeLogs);
        String observedStage = inferFailureStage(safeLogs, deployment.getErrorMessage());

        for (DiagnosticRule rule : RULES) {
            List<DiagnosisEvidence> matched = findMatchingEvidence(allLines, rule.pattern());
            if (!matched.isEmpty()) {
                String stage = observedStage != null ? observedStage : rule.defaultStage();
                List<String> facts = buildConfirmedFacts(deployment, safeLogs.size(), stage, matched);

                return DeploymentDiagnosisResponse.builder()
                        .deploymentId(deployment.getId())
                        .deploymentStatus(deployment.getStatus())
                        .failureDetected(true)
                        .category(rule.category())
                        .confidence(rule.confidence())
                        .failureStage(stage)
                        .title(rule.title())
                        .summary(rule.summary())
                        .confirmedFacts(facts)
                        .likelyCauses(rule.likelyCauses())
                        .possibleExplanations(rule.possibleExplanations())
                        .suggestedFixes(rule.suggestedFixes())
                        .evidence(matched)
                        .analyzedLogLines(safeLogs.size())
                        .analyzedAt(Instant.now())
                        .build();
            }
        }

        // Honest fallback when no deterministic rule matched with high certainty
        List<DiagnosisEvidence> fallbackEvidence = extractFallbackErrorLines(allLines);
        String stage = observedStage != null ? observedStage : "UNKNOWN";
        List<String> facts = buildConfirmedFacts(deployment, safeLogs.size(), stage, fallbackEvidence);

        return DeploymentDiagnosisResponse.builder()
                .deploymentId(deployment.getId())
                .deploymentStatus(deployment.getStatus())
                .failureDetected(true)
                .category(FailureCategory.UNKNOWN_FAILURE)
                .confidence(ConfidenceLevel.LOW)
                .failureStage(stage)
                .title("Unclassified deployment failure")
                .summary("Insufficient deterministic log signatures matched to identify a single root cause with certainty.")
                .confirmedFacts(facts)
                .likelyCauses(List.of("Execution failed during stage " + stage + " with an unclassified error."))
                .possibleExplanations(List.of(
                        "An application-specific runtime error or non-standard toolchain exit occurred.",
                        "Inspect the raw error lines in the evidence section below to confirm the exact failure."
                ))
                .suggestedFixes(List.of(
                        "Download or inspect the full raw logs around stage " + stage + ".",
                        "Verify recent commits, Dockerfile commands, and Environment Variables."
                ))
                .evidence(fallbackEvidence)
                .analyzedLogLines(safeLogs.size())
                .analyzedAt(Instant.now())
                .build();
    }

    private List<DiagnosisEvidence> collectSearchableLines(Deployment deployment, List<DeploymentLog> logs) {
        List<DiagnosisEvidence> lines = new ArrayList<>();
        for (DeploymentLog log : logs) {
            if (log.getMessage() == null || log.getMessage().isBlank()) {
                continue;
            }
            lines.add(DiagnosisEvidence.builder()
                    .sequenceNumber(log.getSequenceNumber())
                    .stage(log.getStage() != null ? log.getStage().name() : DeploymentStage.SYSTEM.name())
                    .source(log.getSource() != null ? log.getSource().name() : LogSource.SYSTEM.name())
                    .line(log.getMessage())
                    .timestamp(log.getTimestamp())
                    .build());
        }

        String errorMsg = deployment.getErrorMessage();
        if (errorMsg != null && !errorMsg.isBlank()) {
            boolean alreadyPresent = lines.stream().anyMatch(e -> e.getLine().contains(errorMsg));
            if (!alreadyPresent) {
                lines.add(DiagnosisEvidence.builder()
                        .sequenceNumber(0)
                        .stage(inferFailureStage(logs, errorMsg))
                        .source("DEPLOYMENT_ERROR")
                        .line(errorMsg)
                        .timestamp(deployment.getFinishedAt() != null ? deployment.getFinishedAt() : Instant.now())
                        .build());
            }
        }
        return lines;
    }

    private List<DiagnosisEvidence> findMatchingEvidence(List<DiagnosisEvidence> lines, Pattern pattern) {
        List<DiagnosisEvidence> matches = new ArrayList<>();
        for (DiagnosisEvidence entry : lines) {
            if (pattern.matcher(entry.getLine()).find()) {
                matches.add(entry);
                if (matches.size() >= MAX_EVIDENCE_LINES) {
                    break;
                }
            }
        }
        return matches;
    }

    private List<DiagnosisEvidence> extractFallbackErrorLines(List<DiagnosisEvidence> lines) {
        List<DiagnosisEvidence> errors = new ArrayList<>();
        for (int i = lines.size() - 1; i >= 0 && errors.size() < MAX_EVIDENCE_LINES; i--) {
            DiagnosisEvidence entry = lines.get(i);
            String lower = entry.getLine().toLowerCase(Locale.ROOT);
            if ("STDERR".equals(entry.getSource())
                    || "DEPLOYMENT_ERROR".equals(entry.getSource())
                    || lower.contains("error")
                    || lower.contains("failed")
                    || lower.contains("exception")) {
                errors.add(entry);
            }
        }
        Collections.reverse(errors);
        if (errors.isEmpty() && !lines.isEmpty()) {
            int start = Math.max(0, lines.size() - Math.min(5, lines.size()));
            return new ArrayList<>(lines.subList(start, lines.size()));
        }
        return errors;
    }

    private String inferFailureStage(List<DeploymentLog> logs, String errorMessage) {
        for (int i = logs.size() - 1; i >= 0; i--) {
            DeploymentStage stage = logs.get(i).getStage();
            if (stage != null && stage != DeploymentStage.SYSTEM && stage != DeploymentStage.CONTAINER) {
                return stage.name();
            }
        }
        if (errorMessage != null) {
            String lower = errorMessage.toLowerCase(Locale.ROOT);
            if (lower.contains("health check")) return DeploymentStage.HEALTH_CHECKING.name();
            if (lower.contains("container") || lower.contains("port")) return DeploymentStage.STARTING.name();
            if (lower.contains("docker") || lower.contains("build")) return DeploymentStage.BUILDING.name();
            if (lower.contains("layout") || lower.contains("detect")) return DeploymentStage.DETECTING.name();
            if (lower.contains("clone") || lower.contains("branch")) return DeploymentStage.CLONING.name();
        }
        return null;
    }

    private List<String> buildConfirmedFacts(
            Deployment deployment,
            int totalLogLines,
            String stage,
            List<DiagnosisEvidence> evidence
    ) {
        List<String> facts = new ArrayList<>();
        facts.add("Deployment status is FAILED (observed failure stage: " + stage + ").");
        facts.add("Analyzed " + totalLogLines + " persisted deployment log lines.");
        if (deployment.getErrorMessage() != null && !deployment.getErrorMessage().isBlank()) {
            facts.add("Recorded failure summary: " + deployment.getErrorMessage());
        }
        if (!evidence.isEmpty()) {
            facts.add("Matched " + evidence.size() + " supporting log line(s) from execution output.");
        }
        return facts;
    }
}
