export type DeploymentStatus =
  | 'QUEUED'
  | 'CLONING'
  | 'DETECTING'
  | 'BUILDING'
  | 'STARTING'
  | 'HEALTH_CHECKING'
  | 'SUCCESS'
  | 'FAILED'
  | 'CANCELLED';

export type DeploymentTrigger = 'MANUAL' | 'WEBHOOK' | 'RETRY' | 'ROLLBACK';

export type RollbackStatus = 'IN_PROGRESS' | 'SUCCEEDED' | 'FAILED';

export type DeploymentStage =
  | 'QUEUED'
  | 'CLONING'
  | 'DETECTING'
  | 'BUILDING'
  | 'STARTING'
  | 'HEALTH_CHECKING';

export interface Deployment {
  id: string;
  projectId: string;
  projectName?: string;
  status: DeploymentStatus;
  trigger: DeploymentTrigger;
  commitSha?: string;
  commitAuthor?: string;
  commitMessage?: string;
  commitBranch?: string;
  branch?: string;
  queuedAt?: string;
  startedAt?: string;
  finishedAt?: string;
  durationSeconds?: number;
  errorMessage?: string;
  dockerImageTag?: string;
  containerId?: string;
  containerPort?: number;
  allocatedPort?: number;
  rollbackFromDeploymentId?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface RollbackCandidate {
  deploymentId: string;
  trigger: DeploymentTrigger;
  commitSha?: string;
  commitBranch: string;
  commitMessage?: string;
  commitAuthor?: string;
  dockerImageTag: string;
  active: boolean;
  imageAvailable: boolean;
  eligible: boolean;
  createdAt?: string;
  finishedAt?: string;
}

export interface RollbackHistoryEntry {
  id: string;
  projectId: string;
  targetDeploymentId: string;
  rollbackDeploymentId: string;
  previousDeploymentId?: string;
  targetCommitBranch?: string;
  targetCommitSha?: string;
  dockerImageTag: string;
  status: RollbackStatus;
  reason?: string;
  errorMessage?: string;
  triggeredByName?: string;
  createdAt?: string;
  completedAt?: string;
}

export type ConfidenceLevel = 'HIGH' | 'MEDIUM' | 'LOW';

export type FailureCategory =
  | 'LOOPBACK_BIND_OR_PORT_MISMATCH'
  | 'HEALTH_CHECK_TIMEOUT'
  | 'DATABASE_CONNECTIVITY'
  | 'MISSING_ENV_VAR'
  | 'MAVEN_BUILD_FAILURE'
  | 'NODE_BUILD_FAILURE'
  | 'DOCKER_BUILD_FAILURE'
  | 'PROJECT_DETECTION_FAILURE'
  | 'GIT_CLONE_FAILURE'
  | 'CONTAINER_OOM_OR_CRASH'
  | 'NONE'
  | 'UNKNOWN_FAILURE';

export interface DiagnosisEvidence {
  sequenceNumber: number;
  stage?: string;
  source?: string;
  line: string;
  timestamp?: string;
}

export interface LlmExplanation {
  status: 'GENERATED' | 'DISABLED' | 'UNAVAILABLE' | string;
  provider?: string;
  model?: string;
  narrative?: string;
  actionableSteps?: string[];
  note?: string;
  generatedAt?: string;
}

export interface DeploymentDiagnosis {
  deploymentId: string;
  deploymentStatus: DeploymentStatus;
  failureDetected: boolean;
  category: FailureCategory;
  confidence: ConfidenceLevel;
  failureStage?: string;
  title: string;
  summary: string;
  confirmedFacts: string[];
  likelyCauses: string[];
  possibleExplanations: string[];
  suggestedFixes: string[];
  evidence: DiagnosisEvidence[];
  analyzedLogLines: number;
  analyzedAt?: string;
  aiExplanation?: LlmExplanation;
}

export interface DeploymentLogEntry {
  id?: string;
  deploymentId?: string;
  sequenceNumber: number;
  stage: DeploymentStage | string;
  source?: 'SYSTEM' | 'BUILD' | 'CONTAINER' | string;
  message: string;
  timestamp: string;
}

export interface ContainerMetrics {
  cpuPercentage: number;
  memoryUsageBytes: number;
  memoryLimitBytes: number;
  memoryUsagePercentage: number;
  pidsCount: number;
  restartCount: number;
  uptimeSeconds: number;
}

export interface DeploymentHealthReport {
  deploymentId: string;
  status: 'HEALTHY' | 'DEGRADED' | 'UNHEALTHY' | 'UNKNOWN';
  httpStatusCode?: number;
  responseLatencyMs?: number;
  consecutiveFailures: number;
  lastCheckedAt: string;
  metrics?: ContainerMetrics;
}
