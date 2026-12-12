import React, { useState, useEffect, useRef, useCallback } from 'react';
import { 
  Rocket, 
  RefreshCw, 
  XCircle, 
  Download, 
  CheckCircle2, 
  Clock, 
  Loader2, 
  AlertCircle,
  FolderGit2,
  Search,
  ArrowDownCircle,
  History,
  GitBranch,
  ExternalLink,
  ChevronRight,
  Terminal as TerminalIcon,
  Copy,
  Check,
  RotateCcw,
  SkipForward,
  Stethoscope,
  AlertTriangle,
  Wrench,
  Lightbulb,
  HelpCircle,
  Sparkles
} from 'lucide-react';
import axios from 'axios';
import { useLocation } from 'react-router-dom';
import { useProjects } from '../context/ProjectContext';
import { deploymentsApi } from '../api/deployments';
import type {
  Deployment,
  DeploymentLogEntry,
  DeploymentStatus,
  RollbackCandidate,
  RollbackHistoryEntry,
  DeploymentDiagnosis,
  ConfidenceLevel,
} from '../types/deployment';

const confidenceBadgeStyles: Record<ConfidenceLevel, string> = {
  HIGH: 'bg-[#166534]/10 text-[#166534] border-[#166534]/25',
  MEDIUM: 'bg-[#C2410C]/10 text-[#C2410C] border-[#C2410C]/25',
  LOW: 'bg-[#4E1A35]/10 text-[#4E1A35] border-[#4E1A35]/20',
};

const formatDoctorLabel = (value?: string): string => {
  if (!value) return 'UNKNOWN';
  return value.replace(/_/g, ' ');
};

const DeploymentDoctorPanel: React.FC<{ deployment: Deployment }> = ({ deployment }) => {
  const toast = useToast();
  const toastRef = useRef(toast);
  toastRef.current = toast;

  const [diagnosis, setDiagnosis] = useState<DeploymentDiagnosis | null>(null);
  const [isLoading, setIsLoading] = useState(false);
  const [isLoadingAi, setIsLoadingAi] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const fetchDiagnosis = useCallback(async (includeAi = false) => {
    if (includeAi) {
      setIsLoadingAi(true);
    } else {
      setIsLoading(true);
    }
    setError(null);
    try {
      const result = await deploymentsApi.getDeploymentDiagnosis(deployment.id, includeAi);
      setDiagnosis(result);
      if (includeAi && result.aiExplanation) {
        if (result.aiExplanation.status === 'GENERATED') {
          toastRef.current.success('AI explanation generated.');
        } else {
          toastRef.current.info(result.aiExplanation.note || 'AI explanation is unavailable right now.');
        }
      }
    } catch {
      setError('Unable to run Deployment Doctor analysis right now.');
      if (includeAi) {
        toastRef.current.error('Failed to reach Deployment Doctor AI endpoint.');
      }
    } finally {
      if (includeAi) {
        setIsLoadingAi(false);
      } else {
        setIsLoading(false);
      }
    }
  }, [deployment.id]);

  useEffect(() => {
    if (deployment.status === 'FAILED') {
      fetchDiagnosis(false);
    } else {
      setDiagnosis(null);
      setError(null);
    }
  }, [deployment.id, deployment.status, fetchDiagnosis]);

  return (
    <div className="bg-white rounded-2xl border border-[#ECD8C8] shadow-sm overflow-hidden">
      {/* Header */}
      <div className="px-5 py-4 bg-[#FFF8F2] border-b border-[#ECD8C8] flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <div className="w-9 h-9 rounded-xl bg-[#4E1A35] text-white flex items-center justify-center shadow-sm">
            <Stethoscope className="w-4 h-4" />
          </div>
          <div>
            <div className="flex items-center gap-2 flex-wrap">
              <h3 className="text-sm font-bold text-[#1F1614] tracking-tight">
                Deployment Doctor
              </h3>
              {diagnosis && (
                <>
                  <span
                    className={`inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-semibold border ${
                      confidenceBadgeStyles[diagnosis.confidence]
                    }`}
                  >
                    {diagnosis.confidence} CONFIDENCE
                  </span>
                  <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-[#FDF2E9] text-[#5C4B46] border border-[#ECD8C8]">
                    {formatDoctorLabel(diagnosis.category)}
                  </span>
                  {diagnosis.failureStage && (
                    <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-[#C2410C]/10 text-[#C2410C] border border-[#C2410C]/20">
                      Stage: {formatDoctorLabel(diagnosis.failureStage)}
                    </span>
                  )}
                </>
              )}
            </div>
            <p className="text-xs text-[#7D6963] mt-0.5">
              Deterministic log diagnosis separating confirmed evidence from likely causes
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={() => fetchDiagnosis(true)}
            disabled={isLoading || isLoadingAi}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-[#4E1A35] text-white hover:bg-[#3B1328] disabled:opacity-60 transition-colors cursor-pointer"
          >
            <Sparkles className={`w-3.5 h-3.5 ${isLoadingAi ? 'animate-pulse' : ''}`} />
            {isLoadingAi ? 'Generating AI Brief...' : 'Explain with AI'}
          </button>

          <button
            type="button"
            onClick={() => fetchDiagnosis(false)}
            disabled={isLoading || isLoadingAi}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium bg-white text-[#4E1A35] border border-[#ECD8C8] hover:bg-[#FDF2E9] disabled:opacity-60 transition-colors cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isLoading ? 'animate-spin' : ''}`} />
            {isLoading ? 'Analyzing...' : 'Re-analyze'}
          </button>
        </div>
      </div>

      {/* Body */}
      <div className="p-5 space-y-5">
        {isLoading && !diagnosis && (
          <div className="flex items-center gap-2.5 text-sm text-[#5C4B46] py-4">
            <Loader2 className="w-4 h-4 animate-spin text-[#C2410C]" />
            <span>Inspecting persisted deployment logs for failure signatures...</span>
          </div>
        )}

        {error && (
          <div className="rounded-xl border border-[#C2410C]/25 bg-[#FFF8F2] p-3.5 flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-xs text-[#C2410C]">
              <AlertCircle className="w-4 h-4 shrink-0" />
              <span>{error}</span>
            </div>
            <button
              type="button"
              onClick={() => fetchDiagnosis(false)}
              className="text-xs font-semibold text-[#4E1A35] hover:underline cursor-pointer"
            >
              Retry
            </button>
          </div>
        )}

        {diagnosis && (
          <>
            {/* Summary Banner */}
            <div className="rounded-xl bg-[#FDF2E9] border border-[#ECD8C8] p-4">
              <div className="flex items-start justify-between gap-3 flex-wrap">
                <div>
                  <h4 className="text-sm font-bold text-[#1F1614]">{diagnosis.title}</h4>
                  <p className="text-xs text-[#5C4B46] mt-1 leading-relaxed">
                    {diagnosis.summary}
                  </p>
                </div>
                <span className="text-[11px] font-mono text-[#7D6963] bg-white px-2.5 py-1 rounded-md border border-[#ECD8C8] shrink-0">
                  {diagnosis.analyzedLogLines} log lines inspected
                </span>
              </div>
            </div>

            {/* Optional AI Explanation Layer (rendered immediately under Summary for visibility) */}
            {isLoadingAi && (
              <div className="rounded-xl border border-[#4E1A35]/20 bg-[#FDF2E9]/70 p-4 flex items-center gap-2.5 text-xs text-[#4E1A35]">
                <Loader2 className="w-4 h-4 animate-spin shrink-0" />
                <span>Generating AI explanation grounded in deterministic facts and redacted logs...</span>
              </div>
            )}

            {!isLoadingAi && diagnosis.aiExplanation && (
              <div className="rounded-xl border border-[#4E1A35]/25 bg-[#FDF2E9]/85 p-4 space-y-2.5">
                <div className="flex items-center justify-between gap-2 flex-wrap">
                  <div className="flex items-center gap-2">
                    <Sparkles className="w-4 h-4 text-[#4E1A35]" />
                    <h5 className="text-xs font-bold uppercase tracking-wider text-[#4E1A35]">
                      AI Explanation
                    </h5>
                  </div>
                  <span className="text-[11px] font-mono px-2 py-0.5 rounded bg-white border border-[#ECD8C8] text-[#5C4B46]">
                    {diagnosis.aiExplanation.status}
                    {diagnosis.aiExplanation.provider ? ` • ${diagnosis.aiExplanation.provider}/${diagnosis.aiExplanation.model || 'default'}` : ''}
                  </span>
                </div>

                {diagnosis.aiExplanation.status === 'GENERATED' ? (
                  <>
                    {diagnosis.aiExplanation.narrative && (
                      <p className="text-xs text-[#1F1614] leading-relaxed">
                        {diagnosis.aiExplanation.narrative}
                      </p>
                    )}
                    {diagnosis.aiExplanation.actionableSteps && diagnosis.aiExplanation.actionableSteps.length > 0 && (
                      <ul className="space-y-1.5 pt-1">
                        {diagnosis.aiExplanation.actionableSteps.map((step, idx) => (
                          <li key={idx} className="text-xs text-[#5C4B46] flex items-start gap-2">
                            <span className="w-1.5 h-1.5 rounded-full bg-[#4E1A35] mt-1.5 shrink-0" />
                            <span>{step}</span>
                          </li>
                        ))}
                      </ul>
                    )}
                    <p className="text-[11px] text-[#7D6963] pt-0.5">
                      Grounded in deterministic Deployment Doctor facts and redacted logs.
                    </p>
                  </>
                ) : (
                  <p className="text-xs text-[#5C4B46] leading-relaxed">
                    {diagnosis.aiExplanation.note || 'Optional AI explanation is unavailable; deterministic root-cause facts below remain authoritative.'}
                  </p>
                )}
              </div>
            )}

            {/* Confirmed Facts & Verbatim Evidence */}
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
              {/* Confirmed Facts */}
              <div className="rounded-xl border border-[#ECD8C8] bg-white p-4 space-y-2.5">
                <div className="flex items-center gap-2">
                  <CheckCircle2 className="w-4 h-4 text-[#4E1A35]" />
                  <h5 className="text-xs font-bold uppercase tracking-wider text-[#4E1A35]">
                    Confirmed Facts
                  </h5>
                </div>
                {diagnosis.confirmedFacts.length > 0 ? (
                  <ul className="space-y-1.5">
                    {diagnosis.confirmedFacts.map((fact, idx) => (
                      <li key={idx} className="text-xs text-[#1F1614] flex items-start gap-2">
                        <span className="w-1.5 h-1.5 rounded-full bg-[#4E1A35] mt-1.5 shrink-0" />
                        <span className="leading-relaxed">{fact}</span>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="text-xs text-[#7D6963]">
                    No specific confirmed facts recorded.
                  </p>
                )}
              </div>

              {/* Likely Causes & Possible Explanations */}
              <div className="rounded-xl border border-[#ECD8C8] bg-white p-4 space-y-3">
                <div className="space-y-2">
                  <div className="flex items-center gap-2">
                    <AlertTriangle className="w-4 h-4 text-[#C2410C]" />
                    <h5 className="text-xs font-bold uppercase tracking-wider text-[#C2410C]">
                      Likely Causes
                    </h5>
                  </div>
                  {diagnosis.likelyCauses.length > 0 ? (
                    <ul className="space-y-1.5">
                      {diagnosis.likelyCauses.map((cause, idx) => (
                        <li key={idx} className="text-xs text-[#1F1614] flex items-start gap-2">
                          <span className="w-1.5 h-1.5 rounded-full bg-[#C2410C] mt-1.5 shrink-0" />
                          <span className="leading-relaxed">{cause}</span>
                        </li>
                      ))}
                    </ul>
                  ) : (
                    <p className="text-xs text-[#7D6963]">
                      No high-confidence root cause signature matched the logs.
                    </p>
                  )}
                </div>

                {diagnosis.possibleExplanations.length > 0 && (
                  <div className="pt-2.5 border-t border-[#ECD8C8]/70 space-y-2">
                    <div className="flex items-center gap-2">
                      <HelpCircle className="w-3.5 h-3.5 text-[#7D6963]" />
                      <h6 className="text-[11px] font-bold uppercase tracking-wider text-[#5C4B46]">
                        Possible Explanations
                      </h6>
                    </div>
                    <ul className="space-y-1.5">
                      {diagnosis.possibleExplanations.map((item, idx) => (
                        <li key={idx} className="text-xs text-[#5C4B46] flex items-start gap-2">
                          <span className="w-1.5 h-1.5 rounded-full bg-[#7D6963] mt-1.5 shrink-0" />
                          <span className="leading-relaxed">{item}</span>
                        </li>
                      ))}
                    </ul>
                  </div>
                )}
              </div>
            </div>

            {/* Verbatim Log Evidence */}
            <div className="space-y-2">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2">
                  <TerminalIcon className="w-4 h-4 text-[#4E1A35]" />
                  <h5 className="text-xs font-bold uppercase tracking-wider text-[#4E1A35]">
                    Verbatim Log Evidence
                  </h5>
                </div>
                <span className="text-[11px] text-[#7D6963]">
                  Exact lines from persisted logs
                </span>
              </div>

              {diagnosis.evidence.length > 0 ? (
                <div className="rounded-xl border border-[#4E1A35]/30 bg-[#1A1015] text-[#F5EBE2] p-3 font-mono text-xs space-y-1.5 max-h-48 overflow-y-auto">
                  {diagnosis.evidence.map((ev, idx) => (
                    <div key={`${ev.sequenceNumber}-${idx}`} className="flex items-start gap-2 leading-relaxed">
                      <span className="text-[#C2410C] shrink-0 select-none">
                        #{ev.sequenceNumber}
                      </span>
                      {ev.stage && (
                        <span className="text-[#D8B4C6] shrink-0 select-none">
                          [{ev.stage}]
                        </span>
                      )}
                      <span className="break-all text-[#F5EBE2]">{ev.line}</span>
                    </div>
                  ))}
                </div>
              ) : (
                <div className="rounded-xl border border-[#ECD8C8] bg-[#FFF8F2] px-3.5 py-2.5 text-xs text-[#7D6963]">
                  No specific error signature lines were captured in persisted logs. Check the full terminal log stream below for context.
                </div>
              )}
            </div>

            {/* Suggested Fixes */}
            {diagnosis.suggestedFixes.length > 0 && (
              <div className="rounded-xl border border-[#ECD8C8] bg-[#FFF8F2] p-4 space-y-2.5">
                <div className="flex items-center gap-2">
                  <Wrench className="w-4 h-4 text-[#C2410C]" />
                  <h5 className="text-xs font-bold uppercase tracking-wider text-[#1F1614]">
                    Suggested Fixes
                  </h5>
                </div>
                <ol className="space-y-2">
                  {diagnosis.suggestedFixes.map((fix, idx) => (
                    <li key={idx} className="flex items-start gap-2.5 text-xs text-[#1F1614]">
                      <span className="w-5 h-5 rounded-md bg-white border border-[#ECD8C8] text-[#4E1A35] font-bold flex items-center justify-center shrink-0 text-[11px]">
                        {idx + 1}
                      </span>
                      <span className="leading-relaxed pt-0.5">{fix}</span>
                    </li>
                  ))}
                </ol>
                <div className="pt-1 flex items-center gap-1.5 text-[11px] text-[#7D6963]">
                  <Lightbulb className="w-3.5 h-3.5 text-[#C2410C] shrink-0" />
                  <span>After applying a fix or updating environment variables, trigger a new deployment to verify.</span>
                </div>
              </div>
            )}
          </>
        )}
      </div>
    </div>
  );
};
import { Card, CardHeader, CardTitle, CardContent } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { Skeleton } from '../components/ui/Skeleton';
import { useToast } from '../context/ToastContext';

const STAGES = [
  { key: 'QUEUED', label: '1. QUEUED', title: 'Job Enqueued' },
  { key: 'CLONING', label: '2. CLONING', title: 'Git Shallow Clone' },
  { key: 'DETECTING', label: '3. DETECTING', title: 'Stack Detection' },
  { key: 'BUILDING', label: '4. BUILDING', title: 'Docker Build' },
  { key: 'STARTING', label: '5. STARTING', title: 'Port & Container' },
  { key: 'HEALTH_CHECKING', label: '6. HEALTH', title: 'Readiness Probe' },
];

const STAGE_ORDER: Record<string, number> = {
  QUEUED: 0,
  CLONING: 1,
  DETECTING: 2,
  BUILDING: 3,
  STARTING: 4,
  HEALTH_CHECKING: 5,
  SUCCESS: 6,
};

type StageVisualState = 'completed' | 'current' | 'failed' | 'cancelled' | 'skipped' | 'pending';

const inferStopStageIndex = (deployment: Deployment): number => {
  const msg = (deployment.errorMessage || '').toLowerCase();
  if (msg.includes('health') || msg.includes('readiness') || deployment.containerId) return 5;
  if (msg.includes('start') || msg.includes('port') || msg.includes('container') || deployment.dockerImageTag) return 4;
  if (msg.includes('build') || msg.includes('docker')) return 3;
  if (msg.includes('detect') || msg.includes('layout') || msg.includes('unsupported project')) return 2;
  if (msg.includes('clone') || msg.includes('git')) return 1;
  if (deployment.startedAt) return 1;
  return 0;
};

const getStageStatus = (deployment: Deployment, idx: number): StageVisualState => {
  if (deployment.trigger === 'ROLLBACK' && idx >= 1 && idx <= 3) {
    return 'skipped';
  }

  if (deployment.status === 'SUCCESS') return 'completed';

  if (deployment.status === 'FAILED') {
    const failedIdx = inferStopStageIndex(deployment);
    if (idx < failedIdx) return 'completed';
    if (idx === failedIdx) return 'failed';
    return 'pending';
  }

  if (deployment.status === 'CANCELLED') {
    const cancelledIdx = inferStopStageIndex(deployment);
    if (idx < cancelledIdx) return 'completed';
    if (idx === cancelledIdx) return 'cancelled';
    return 'pending';
  }

  const activeIdx = STAGE_ORDER[deployment.status] ?? 0;
  if (idx < activeIdx) return 'completed';
  if (idx === activeIdx) return 'current';
  return 'pending';
};

const StagePipelineBar: React.FC<{ deployment: Deployment; compact?: boolean }> = ({
  deployment,
  compact = false,
}) => (
  <div className={`grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 ${compact ? 'gap-2 pt-2.5' : 'gap-2.5 pt-1'} text-xs`}>
    {STAGES.map((s, idx) => {
      const state = getStageStatus(deployment, idx);

      let borderClass = compact
        ? 'border-[#ECD8C8] bg-white text-[#7D6963]'
        : 'border-[#ECD8C8] bg-[#FFF8F2] text-[#7D6963]';
      let icon = <Clock className="w-3.5 h-3.5 text-[#9B857D] shrink-0" />;

      if (state === 'completed') {
        borderClass = 'border-[#BBF7D0] bg-[#DCFCE7] text-[#15803D]';
        icon = <CheckCircle2 className="w-3.5 h-3.5 text-[#15803D] shrink-0" />;
      } else if (state === 'current') {
        borderClass = 'border-[#C2410C]/40 bg-[#FFEDD5] text-[#C2410C] animate-pulse';
        icon = <Loader2 className="w-3.5 h-3.5 animate-spin text-[#C2410C] shrink-0" />;
      } else if (state === 'failed') {
        borderClass = 'border-[#FECACA] bg-[#FEE2E2] text-[#B91C1C]';
        icon = <AlertCircle className="w-3.5 h-3.5 text-[#B91C1C] shrink-0" />;
      } else if (state === 'cancelled') {
        borderClass = 'border-[#ECD8C8] bg-[#F5EBE2] text-[#5C4B46]';
        icon = <XCircle className="w-3.5 h-3.5 text-[#7D6963] shrink-0" />;
      } else if (state === 'skipped') {
        borderClass = 'border-dashed border-[#ECD8C8] bg-[#FFF8F2]/60 text-[#9B857D]';
        icon = <SkipForward className="w-3.5 h-3.5 text-[#9B857D] shrink-0" />;
      }

      return (
        <div
          key={s.key}
          className={`flex flex-col ${compact ? 'p-2 rounded-lg' : 'p-3 rounded-xl'} border transition-all duration-200 ${borderClass}`}
        >
          <span className="text-[10px] font-semibold flex items-center gap-1.5 font-mono">
            {icon}
            <span className="truncate">{s.label}</span>
          </span>
          <span className="text-[11px] font-medium mt-1 truncate">
            {state === 'skipped' ? 'Image Reused' : s.title}
          </span>
        </div>
      );
    })}
  </div>
);

export const DeploymentsPage: React.FC = () => {
  const { activeProject, projects, selectProject } = useProjects();
  const toast = useToast();
  const location = useLocation();

  const [deployments, setDeployments] = useState<Deployment[]>([]);
  const [selectedDeployment, setSelectedDeployment] = useState<Deployment | null>(null);
  const [isLoadingDeployments, setIsLoadingDeployments] = useState(false);
  const [isTriggering, setIsTriggering] = useState(false);
  const [isCancelling, setIsCancelling] = useState(false);
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'RUNNING' | 'SUCCESS' | 'FAILED' | 'CANCELLED'>('ALL');
  const [rollbackCandidates, setRollbackCandidates] = useState<RollbackCandidate[]>([]);
  const [rollbackHistory, setRollbackHistory] = useState<RollbackHistoryEntry[]>([]);
  const [isLoadingRollback, setIsLoadingRollback] = useState(false);
  const [rollingBackTargetId, setRollingBackTargetId] = useState<string | null>(null);

  // Terminal & SSE State
  const [logs, setLogs] = useState<DeploymentLogEntry[]>([]);
  const [sseState, setSseState] = useState<'CONNECTING' | 'CONNECTED' | 'COMPLETED' | 'DISCONNECTED'>('DISCONNECTED');
  const [autoScroll, setAutoScroll] = useState(true);
  const [filterQuery, setFilterQuery] = useState('');
  const [copiedLogs, setCopiedLogs] = useState(false);
  const terminalContainerRef = useRef<HTMLDivElement | null>(null);
  const handledNavKeyRef = useRef<string | null>(null);

  const loadRollbackData = useCallback(async (projectId: string) => {
    setIsLoadingRollback(true);
    try {
      const [candidates, history] = await Promise.all([
        deploymentsApi.getRollbackCandidates(projectId),
        deploymentsApi.getRollbackHistory(projectId),
      ]);
      setRollbackCandidates(Array.isArray(candidates) ? candidates : []);
      setRollbackHistory(Array.isArray(history) ? history : []);
    } catch {
      setRollbackCandidates([]);
      setRollbackHistory([]);
    } finally {
      setIsLoadingRollback(false);
    }
  }, []);

  // 1. Fetch deployments when active project changes
  useEffect(() => {
    setStatusFilter('ALL');
    if (!activeProject) {
      setDeployments([]);
      setSelectedDeployment(null);
      setRollbackCandidates([]);
      setRollbackHistory([]);
      return;
    }

    let isCancelled = false;
    const state = location.state as { triggeredDeployment?: Deployment } | null;
    const stateTriggered = state?.triggeredDeployment;
    const matchingTriggered =
      stateTriggered && stateTriggered.projectId === activeProject.id ? stateTriggered : null;

    const loadDeployments = async () => {
      setIsLoadingDeployments(true);
      try {
        const page = await deploymentsApi.getProjectDeployments(activeProject.id, 0, 30);
        if (isCancelled) return;
        const merged = matchingTriggered && !page.content.some((d) => d.id === matchingTriggered.id)
          ? [matchingTriggered, ...page.content]
          : page.content;
        setDeployments(merged);
        if (merged.length > 0) {
          setSelectedDeployment((prev) => {
            if (matchingTriggered) return matchingTriggered;
            if (prev && merged.some((d) => d.id === prev.id)) {
              return merged.find((d) => d.id === prev.id)!;
            }
            return merged[0];
          });
        } else {
          setSelectedDeployment(null);
        }
      } catch {
        if (!isCancelled) {
          setDeployments(matchingTriggered ? [matchingTriggered] : []);
          setSelectedDeployment(matchingTriggered);
        }
      } finally {
        if (!isCancelled) {
          setIsLoadingDeployments(false);
        }
      }
    };

    loadDeployments();
    loadRollbackData(activeProject.id);

    return () => {
      isCancelled = true;
    };
  }, [activeProject?.id, loadRollbackData]);

  // 1b. Pick up a deployment or project selection once per navigation from Header or Overview
  useEffect(() => {
    if (handledNavKeyRef.current === location.key) return;
    const state = location.state as { triggeredDeployment?: Deployment; selectedProjectId?: string } | null;
    if (!state?.selectedProjectId && !state?.triggeredDeployment) return;

    handledNavKeyRef.current = location.key;

    if (state.selectedProjectId && activeProject?.id !== state.selectedProjectId) {
      selectProject(state.selectedProjectId);
    }
    const triggered = state.triggeredDeployment;
    if (triggered && (!activeProject || triggered.projectId === activeProject.id)) {
      setDeployments((prev) =>
        prev.some((d) => d.id === triggered.id) ? prev : [triggered, ...prev]
      );
      setSelectedDeployment(triggered);
    }
  }, [location.key, location.state, activeProject?.id, selectProject]);

  // 2. Stream logs or load historical logs for the selected deployment
  useEffect(() => {
    if (!selectedDeployment) {
      setLogs([]);
      setSseState('DISCONNECTED');
      return;
    }

    let isCancelled = false;
    const mergeLogEntries = (existing: DeploymentLogEntry[], incoming: DeploymentLogEntry[]) => {
      const bySeq = new Map<number, DeploymentLogEntry>();
      for (const item of existing) bySeq.set(item.sequenceNumber, item);
      for (const item of incoming) bySeq.set(item.sequenceNumber, item);
      return Array.from(bySeq.values()).sort((a, b) => a.sequenceNumber - b.sequenceNumber);
    };

    setLogs([]);
    setSseState('CONNECTING');

    // Load all persisted historical log pages (handles deployments with >100 lines)
    deploymentsApi.getAllHistoricalLogs(selectedDeployment.id)
      .then((allLogs) => {
        if (!isCancelled && allLogs.length > 0) {
          setLogs((prev) => mergeLogEntries(prev, allLogs));
        }
      })
      .catch(() => {});

    // If terminal state, we are done
    if (['SUCCESS', 'FAILED', 'CANCELLED'].includes(selectedDeployment.status)) {
      setSseState('COMPLETED');
      return () => {
        isCancelled = true;
      };
    }

    // Subscribe to live SSE stream
    const unsubscribe = deploymentsApi.streamLogs(selectedDeployment.id, {
      onConnected: () => {
        setSseState('CONNECTED');
      },
      onLog: (newLog) => {
        setLogs((prev) => mergeLogEntries(prev, [newLog]));
      },
      onStatus: (newStatus) => {
        setSelectedDeployment((prev) => prev ? { ...prev, status: newStatus as DeploymentStatus } : prev);
        setDeployments((prev) => 
          prev.map((d) => d.id === selectedDeployment.id ? { ...d, status: newStatus as DeploymentStatus } : d)
        );
      },
      onComplete: (finalStatus) => {
        setSelectedDeployment((prev) => prev ? { ...prev, status: finalStatus as DeploymentStatus } : prev);
        setDeployments((prev) => 
          prev.map((d) => d.id === selectedDeployment.id ? { ...d, status: finalStatus as DeploymentStatus } : d)
        );
        setSseState('COMPLETED');
        if (activeProject) {
          loadRollbackData(activeProject.id);
        }
      },
      onError: () => {
        setSseState('DISCONNECTED');
      },
    });

    return () => {
      isCancelled = true;
      unsubscribe();
    };
  }, [selectedDeployment?.id]);

  // Auto-scroll only within the terminal log container (not the outer page)
  useEffect(() => {
    const container = terminalContainerRef.current;
    if (autoScroll && container) {
      container.scrollTop = container.scrollHeight;
    }
  }, [logs, autoScroll]);

  // Handle Trigger Deployment
  const handleTriggerDeployment = async () => {
    if (!activeProject || isTriggering) return;
    setIsTriggering(true);

    try {
      const newDep = await deploymentsApi.triggerDeployment(activeProject.id, {
        branch: activeProject.deploymentBranch || 'main',
      });
      setDeployments((prev) => [newDep, ...prev]);
      setSelectedDeployment(newDep);
      toast.success(`Deployment job triggered for branch ${activeProject.deploymentBranch || 'main'}`);
    } catch {
      toast.error('Failed to trigger deployment. Please ensure a worker is available.');
    } finally {
      setIsTriggering(false);
    }
  };

  // Handle Cancel Deployment
  const handleCancelDeployment = async () => {
    if (!selectedDeployment || isCancelling) return;
    if (!window.confirm('Are you sure you want to cancel this deployment?')) return;

    setIsCancelling(true);
    try {
      const updated = await deploymentsApi.cancelDeployment(selectedDeployment.id);
      setSelectedDeployment(updated);
      setDeployments((prev) => prev.map((d) => d.id === updated.id ? updated : d));
      toast.info('Deployment has been cancelled.');
    } catch {
      toast.error('Failed to cancel deployment.');
    } finally {
      setIsCancelling(false);
    }
  };

  // Handle Retry Deployment
  const handleRetryDeployment = async () => {
    if (!selectedDeployment) return;
    try {
      const newDep = await deploymentsApi.retryDeployment(selectedDeployment.id);
      setDeployments((prev) => [newDep, ...prev]);
      setSelectedDeployment(newDep);
      toast.success('Re-deployment enqueued successfully.');
    } catch {
      toast.error('Failed to retry deployment.');
    }
  };

  // Handle Rollback to a Previous Successful Deployment
  const handleRollback = async (targetDeploymentId: string) => {
    if (!activeProject || rollingBackTargetId) return;
    const shortId = targetDeploymentId.substring(0, 8);
    if (!window.confirm(`Rollback ${activeProject.name} to DEP-${shortId} using its preserved Docker image?`)) {
      return;
    }

    setRollingBackTargetId(targetDeploymentId);
    try {
      const rollbackDep = await deploymentsApi.rollbackToDeployment(targetDeploymentId);
      setDeployments((prev) => [rollbackDep, ...prev]);
      setSelectedDeployment(rollbackDep);
      toast.success(`Rollback to DEP-${shortId} initiated.`);
      await loadRollbackData(activeProject.id);
    } catch (err: unknown) {
      const msg = axios.isAxiosError(err)
        ? err.response?.data?.message || err.response?.data?.error
        : null;
      toast.error(msg || `Failed to rollback to DEP-${shortId}.`);
    } finally {
      setRollingBackTargetId(null);
    }
  };

  // Copy Logs to Clipboard
  const handleCopyLogs = () => {
    const rawText = logs.map((l) => `[${l.stage}] ${l.message}`).join('\n');
    navigator.clipboard.writeText(rawText);
    setCopiedLogs(true);
    toast.success('Deployment logs copied to clipboard');
    setTimeout(() => setCopiedLogs(false), 2000);
  };

  // Filtered log lines
  const filteredLogs = filterQuery
    ? logs.filter((l) => l.message.toLowerCase().includes(filterQuery.toLowerCase()) || l.stage.toLowerCase().includes(filterQuery.toLowerCase()))
    : logs;

  if (!activeProject) {
    return (
      <Card className="p-12 text-center space-y-4">
        <div className="w-14 h-14 rounded-2xl bg-[#FDF2E9] border border-[#ECD8C8] flex items-center justify-center mx-auto text-[#C2410C] shadow-sm">
          <FolderGit2 className="w-7 h-7" />
        </div>
        <div>
          <h3 className="text-base font-semibold text-[#1F1614]">No Project Selected</h3>
          <p className="text-xs text-[#5C4B46] max-w-sm mx-auto mt-1">
            Select or create a project from the top navigation to inspect its deployment lifecycle, active container, and real-time streaming logs.
          </p>
        </div>
      </Card>
    );
  }

  return (
    <div className="space-y-6">
      {/* Top Action & Project Selector Bar */}
      <Card className="p-4">
        <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-[#FDF2E9] border border-[#ECD8C8] text-[#C2410C] flex items-center justify-center shadow-sm">
              <Rocket className="w-5 h-5 text-[#C2410C]" />
            </div>
            <div>
              <div className="flex items-center gap-2">
                <select
                  value={activeProject.id}
                  onChange={(e) => selectProject(e.target.value)}
                  className="font-bold text-sm text-[#1F1614] bg-white border border-[#ECD8C8] rounded-lg px-2.5 py-1 cursor-pointer focus:outline-none focus:border-[#C2410C] transition-colors"
                >
                  {projects.map((p) => (
                    <option key={p.id} value={p.id} className="bg-white text-[#1F1614]">
                      {p.name}
                    </option>
                  ))}
                </select>
                <span className="text-xs font-mono text-[#5C4B46] hidden sm:inline">
                  {activeProject.repositoryFullName || 'Local Repo'}
                </span>
              </div>
              <div className="flex items-center gap-2.5 mt-1 text-xs font-mono text-[#5C4B46]">
                <span className="flex items-center gap-1">
                  <GitBranch className="w-3 h-3 text-[#7D6963]" />
                  <span className="text-[#1F1614] font-medium">{activeProject.deploymentBranch || 'main'}</span>
                </span>
                {selectedDeployment?.containerPort ? (
                  <>
                    <span className="text-[#B8A39A]">•</span>
                    <a
                      href={`http://localhost:${selectedDeployment.containerPort}`}
                      target="_blank"
                      rel="noreferrer"
                      className="text-[#15803D] hover:underline flex items-center gap-1 font-mono"
                      title="Open live mapped container host port"
                    >
                      Host Port: {selectedDeployment.containerPort}
                      <ExternalLink className="w-2.5 h-2.5" />
                    </a>
                  </>
                ) : activeProject.port ? (
                  <>
                    <span className="text-[#B8A39A]">•</span>
                    <span
                      className="text-[#7D6963] font-mono"
                      title="Configured internal container port"
                    >
                      App Port: {activeProject.port}
                    </span>
                  </>
                ) : null}
              </div>
            </div>
          </div>

          <div className="flex items-center gap-2 w-full sm:w-auto">
            <Button
              onClick={handleTriggerDeployment}
              isLoading={isTriggering}
              variant="primary"
              size="md"
              leftIcon={<Rocket className="w-4 h-4" />}
            >
              Deploy Now
            </Button>
          </div>
        </div>
      </Card>

      {/* Main Deployment Console */}
      {isLoadingDeployments ? (
        <Card className="p-12 text-center space-y-3">
          <Loader2 className="w-7 h-7 animate-spin text-[#C2410C] mx-auto" />
          <p className="text-xs text-[#5C4B46] font-mono">Loading deployment pipeline...</p>
        </Card>
      ) : deployments.length === 0 ? (
        <Card className="p-12 text-center space-y-4">
          <div className="w-14 h-14 rounded-2xl bg-[#FDF2E9] border border-[#ECD8C8] flex items-center justify-center mx-auto text-[#C2410C] shadow-sm">
            <History className="w-7 h-7" />
          </div>
          <div>
            <h3 className="text-base font-semibold text-[#1F1614]">No Deployments Executed</h3>
            <p className="text-xs text-[#5C4B46] max-w-sm mx-auto mt-1">
              Trigger your first deployment to build and containerize branch <span className="text-[#4E1A35] font-mono font-semibold">{activeProject.deploymentBranch || 'main'}</span> with the Docker engine.
            </p>
          </div>
          <Button
            onClick={handleTriggerDeployment}
            isLoading={isTriggering}
            variant="primary"
            size="md"
            leftIcon={<Rocket className="w-4 h-4" />}
          >
            Deploy Now
          </Button>
        </Card>
      ) : (
        <div className="space-y-6">
          {/* Deployment Lifecycle Card */}
          {selectedDeployment && (
            <Card className="p-5 space-y-5 relative overflow-hidden">
              <div className="flex flex-col md:flex-row items-start md:items-center justify-between gap-4 pb-4 border-b border-[#F3E3D6]">
                <div className="space-y-1.5">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-mono text-xs font-bold px-2 py-0.5 rounded bg-[#F5EBE2] border border-[#ECD8C8] text-[#4E1A35]">
                      DEP-{selectedDeployment.id.substring(0, 8)}
                    </span>
                    <h2 className="text-base font-bold text-[#1F1614]">Deployment Pipeline</h2>
                    <Badge
                      variant={
                        selectedDeployment.status === 'SUCCESS'
                          ? 'success'
                          : selectedDeployment.status === 'FAILED'
                          ? 'danger'
                          : selectedDeployment.status === 'CANCELLED'
                          ? 'neutral'
                          : 'purple'
                      }
                      dot={!['SUCCESS', 'FAILED', 'CANCELLED'].includes(selectedDeployment.status)}
                    >
                      {selectedDeployment.status}
                    </Badge>
                    {selectedDeployment.trigger === 'ROLLBACK' && (
                      <Badge variant="warning" size="xs">
                        <RotateCcw className="w-2.5 h-2.5 mr-1 inline" />
                        ROLLBACK
                        {selectedDeployment.rollbackFromDeploymentId
                          ? ` → DEP-${selectedDeployment.rollbackFromDeploymentId.substring(0, 8)}`
                          : ''}
                      </Badge>
                    )}
                  </div>

                  <p className="text-xs text-[#5C4B46] font-mono flex flex-wrap items-center gap-x-2 gap-y-1">
                    <span>
                      Trigger: <span className="text-[#1F1614] font-semibold">{selectedDeployment.trigger}</span>
                    </span>
                    <span className="text-[#B8A39A]">•</span>
                    <span>
                      Branch: <span className="text-[#1F1614] font-semibold">{selectedDeployment.commitBranch || selectedDeployment.branch || 'main'}</span>
                    </span>
                    {selectedDeployment.commitSha && (
                      <>
                        <span className="text-[#B8A39A]">•</span>
                        <span>
                          Commit: <span className="text-[#1F1614] font-semibold">{selectedDeployment.commitSha.substring(0, 7)}</span>
                        </span>
                      </>
                    )}
                    {selectedDeployment.durationSeconds && (
                      <>
                        <span className="text-[#B8A39A]">•</span>
                        <span>
                          Duration: <span className="text-[#15803D] font-bold">{selectedDeployment.durationSeconds}s</span>
                        </span>
                      </>
                    )}
                  </p>
                </div>

                <div className="flex flex-wrap items-center gap-2">
                  {!['SUCCESS', 'FAILED', 'CANCELLED'].includes(selectedDeployment.status) ? (
                    <Button
                      onClick={handleCancelDeployment}
                      isLoading={isCancelling}
                      variant="danger"
                      size="sm"
                      leftIcon={<XCircle className="w-3.5 h-3.5" />}
                    >
                      Cancel Deployment
                    </Button>
                  ) : (
                    <>
                      <Button
                        onClick={handleRetryDeployment}
                        variant="primary"
                        size="sm"
                        leftIcon={<RefreshCw className="w-3.5 h-3.5" />}
                      >
                        Re-deploy
                      </Button>
                      {rollbackCandidates.some(
                        (c) => c.deploymentId === selectedDeployment.id && c.eligible
                      ) && (
                        <Button
                          onClick={() => handleRollback(selectedDeployment.id)}
                          isLoading={rollingBackTargetId === selectedDeployment.id}
                          variant="secondary"
                          size="sm"
                          leftIcon={<RotateCcw className="w-3.5 h-3.5 text-[#C2410C]" />}
                        >
                          Rollback Here
                        </Button>
                      )}
                    </>
                  )}

                  <a
                    href={deploymentsApi.getDownloadLogsUrl(selectedDeployment.id)}
                    target="_blank"
                    rel="noreferrer"
                  >
                    <Button
                      variant="secondary"
                      size="sm"
                      leftIcon={<Download className="w-3.5 h-3.5" />}
                    >
                      Raw Logs
                    </Button>
                  </a>
                </div>
              </div>

              {/* 6-Stage Stepper */}
              <StagePipelineBar deployment={selectedDeployment} />
            </Card>
          )}

          {/* Module 11: Deterministic Deployment Doctor */}
          {selectedDeployment && selectedDeployment.status === 'FAILED' && (
            <DeploymentDoctorPanel deployment={selectedDeployment} />
          )}

          {/* Terminal Log Stream Window */}
          <div className="rounded-2xl border border-[#4E1A35]/35 bg-[#1A1015] text-[#F5EBE2] overflow-hidden shadow-lg flex flex-col">
            {/* Terminal Top Titlebar */}
            <div className="px-4 py-3 bg-[#2B1622] border-b border-[#4E1A35]/40 flex flex-col sm:flex-row items-start sm:items-center justify-between gap-3 text-xs">
              <div className="flex items-center gap-3">
                <div className="flex items-center gap-1.5">
                  <span className="w-3 h-3 rounded-full bg-rose-500/80 border border-rose-500/40"></span>
                  <span className="w-3 h-3 rounded-full bg-amber-500/80 border border-amber-500/40"></span>
                  <span className="w-3 h-3 rounded-full bg-emerald-500/80 border border-emerald-500/40"></span>
                </div>
                <div className="flex items-center gap-2 font-mono text-[#E2C8D5] text-[11px]">
                  <TerminalIcon className="w-3.5 h-3.5 text-[#F97316]" />
                  <span>shipit-worker@node0: ~/deployments/{selectedDeployment?.id.substring(0, 8)}.log</span>
                </div>
                <Badge
                  variant={
                    sseState === 'CONNECTED'
                      ? 'success'
                      : sseState === 'CONNECTING'
                      ? 'warning'
                      : sseState === 'COMPLETED'
                      ? 'blue'
                      : 'neutral'
                  }
                  dot={sseState === 'CONNECTED'}
                >
                  SSE: {sseState}
                </Badge>
              </div>

              <div className="flex items-center gap-2 w-full sm:w-auto">
                {/* Search in logs */}
                <div className="relative flex-1 sm:flex-initial">
                  <Search className="w-3.5 h-3.5 text-[#9B7F8E] absolute left-2.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    placeholder="Search logs..."
                    value={filterQuery}
                    onChange={(e) => setFilterQuery(e.target.value)}
                    className="w-full sm:w-44 text-[11px] font-mono pl-8 pr-2.5 py-1.5 rounded-lg bg-[#1A1015] border border-[#4E1A35]/50 text-[#FDF2E9] placeholder-[#8E7281] focus:outline-none focus:border-[#C2410C]"
                  />
                  {filterQuery && (
                    <span className="absolute right-2 top-1/2 -translate-y-1/2 text-[10px] text-[#D8BFC9] font-mono">
                      {filteredLogs.length}
                    </span>
                  )}
                </div>

                {/* Auto-scroll Button */}
                <button
                  onClick={() => setAutoScroll(!autoScroll)}
                  className={`px-2.5 py-1.5 rounded-lg text-[11px] font-mono border transition-colors flex items-center gap-1.5 cursor-pointer ${
                    autoScroll
                      ? 'bg-[#10B981]/15 border-[#10B981]/35 text-[#34D399]'
                      : 'bg-[#1A1015] border-[#4E1A35]/50 text-[#D8BFC9] hover:text-white'
                  }`}
                  title="Auto-scroll to latest log line"
                >
                  <ArrowDownCircle className="w-3.5 h-3.5" />
                  <span>Scroll</span>
                </button>

                {/* Copy logs */}
                <button
                  onClick={handleCopyLogs}
                  className="px-2.5 py-1.5 rounded-lg text-[11px] font-mono border bg-[#1A1015] border-[#4E1A35]/50 text-[#D8BFC9] hover:text-white transition-colors flex items-center gap-1.5 cursor-pointer"
                  title="Copy terminal logs"
                >
                  {copiedLogs ? (
                    <>
                      <Check className="w-3.5 h-3.5 text-[#34D399]" />
                      <span className="text-[#34D399]">Copied</span>
                    </>
                  ) : (
                    <>
                      <Copy className="w-3.5 h-3.5" />
                      <span>Copy</span>
                    </>
                  )}
                </button>
              </div>
            </div>

            {/* Terminal Body */}
            <div
              ref={terminalContainerRef}
              className="p-4 font-mono text-[12px] leading-relaxed overflow-y-auto max-h-[550px] space-y-1 select-text terminal-scanlines"
            >
              {filteredLogs.length === 0 ? (
                <div className="py-12 text-center text-[#9B7F8E] font-mono text-xs space-y-2">
                  <TerminalIcon className="w-6 h-6 mx-auto text-[#7D606F] opacity-70" />
                  <p>
                    {selectedDeployment?.status === 'QUEUED'
                      ? 'Deployment is enqueued. Waiting for worker to acquire via PostgreSQL SKIP LOCKED...'
                      : 'No log output recorded yet for this deployment.'}
                  </p>
                </div>
              ) : (
                filteredLogs.map((log, i) => (
                  <div key={i} className="flex gap-2.5 hover:bg-[#2B1622]/70 px-1.5 py-0.5 rounded transition-colors group">
                    <span className="text-[#8E7281] select-none shrink-0 font-mono text-[10px] w-14 group-hover:text-[#D8BFC9] transition-colors">
                      {log.timestamp ? new Date(log.timestamp).toLocaleTimeString() : `#${log.sequenceNumber}`}
                    </span>
                    <span
                      className={`font-semibold shrink-0 text-[11px] ${
                        log.stage === 'BUILDING'
                          ? 'text-amber-400'
                          : log.stage === 'DETECTING'
                          ? 'text-cyan-400'
                          : log.stage === 'STARTING'
                          ? 'text-indigo-400'
                          : log.stage === 'HEALTH_CHECKING'
                          ? 'text-[#F97316]'
                          : log.stage === 'SUCCESS'
                          ? 'text-emerald-400'
                          : log.stage === 'FAILED'
                          ? 'text-rose-400'
                          : 'text-[#B89CA8]'
                      }`}
                    >
                      [{log.stage}]
                    </span>
                    <span className="text-[#F5EBE2] break-all whitespace-pre-wrap font-mono flex-1">{log.message}</span>
                  </div>
                ))
              )}
            </div>
          </div>

          {/* Past Deployments History Shelf */}
          {deployments.length > 0 && (() => {
            const runningStatuses = new Set(['QUEUED', 'CLONING', 'DETECTING', 'BUILDING', 'STARTING', 'HEALTH_CHECKING']);
            const matchesFilter = (status: string) => {
              if (statusFilter === 'ALL') return true;
              if (statusFilter === 'RUNNING') return runningStatuses.has(status);
              return status === statusFilter;
            };
            const filteredDeployments = deployments.filter((d) => matchesFilter(d.status));
            const filterTabs: Array<{ key: 'ALL' | 'RUNNING' | 'SUCCESS' | 'FAILED' | 'CANCELLED'; label: string; count: number }> = [
              { key: 'ALL', label: 'All', count: deployments.length },
              { key: 'RUNNING', label: 'Running', count: deployments.filter((d) => runningStatuses.has(d.status)).length },
              { key: 'SUCCESS', label: 'Success', count: deployments.filter((d) => d.status === 'SUCCESS').length },
              { key: 'FAILED', label: 'Failed', count: deployments.filter((d) => d.status === 'FAILED').length },
              { key: 'CANCELLED', label: 'Cancelled', count: deployments.filter((d) => d.status === 'CANCELLED').length },
            ];

            return (
              <Card className="p-4 space-y-3.5">
                <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 text-xs font-semibold text-[#1F1614]">
                  <div className="flex items-center gap-2">
                    <History className="w-4 h-4 text-[#C2410C]" />
                    <span>Deployment History ({filteredDeployments.length} runs)</span>
                  </div>

                  {/* Status Filter Pill Bar */}
                  <div className="flex flex-wrap items-center gap-1.5" role="tablist" aria-label="Filter deployments by status">
                    {filterTabs.map((tab) => {
                      const active = statusFilter === tab.key;
                      return (
                        <button
                          key={tab.key}
                          type="button"
                          role="tab"
                          aria-selected={active}
                          onClick={() => setStatusFilter(tab.key)}
                          className={`px-3 py-1 rounded-full text-[11px] font-medium border transition-all duration-150 cursor-pointer flex items-center gap-1.5 ${
                            active
                              ? 'bg-[#C2410C] text-white border-[#C2410C] shadow-sm'
                              : 'bg-white text-[#5C4B46] border-[#ECD8C8] hover:border-[#C2410C]/40 hover:text-[#1F1614]'
                          }`}
                        >
                          <span>{tab.label}</span>
                          <span
                            className={`text-[10px] font-mono px-1.5 rounded-full ${
                              active ? 'bg-white/20 text-white' : 'bg-[#F5EBE2] text-[#5C4B46]'
                            }`}
                          >
                            {tab.count}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                </div>

                {filteredDeployments.length === 0 ? (
                  <div className="py-8 text-center text-xs text-[#7D6963] font-mono border border-dashed border-[#ECD8C8] rounded-xl bg-[#FFF8F2]">
                    No {statusFilter.toLowerCase()} deployments found for this project.
                  </div>
                ) : (
                  <div className="grid grid-cols-1 sm:grid-cols-2 md:grid-cols-3 lg:grid-cols-4 gap-2.5">
                    {filteredDeployments.map((d) => {
                      const isSelected = selectedDeployment?.id === d.id;
                      return (
                        <button
                          key={d.id}
                          onClick={() => setSelectedDeployment(d)}
                          className={`p-3 rounded-xl border text-left transition-all duration-200 cursor-pointer ${
                            isSelected
                              ? 'bg-[#FDF2E9] border-[#C2410C] ring-1 ring-[#C2410C]/30 shadow-sm'
                              : 'bg-[#FFF8F2] border-[#ECD8C8] hover:border-[#C2410C]/40 hover:bg-white'
                          }`}
                        >
                          <div className="flex items-center justify-between mb-1.5">
                            <span className="font-mono text-xs font-bold text-[#1F1614]">
                              DEP-{d.id.substring(0, 8)}
                            </span>
                            <Badge
                              variant={
                                d.status === 'SUCCESS'
                                  ? 'success'
                                  : d.status === 'FAILED'
                                  ? 'danger'
                                  : d.status === 'CANCELLED'
                                  ? 'neutral'
                                  : 'blue'
                              }
                              size="xs"
                            >
                              {d.status}
                            </Badge>
                          </div>
                          <p className="text-[11px] text-[#5C4B46] font-mono truncate">
                            {d.commitBranch || d.branch || 'main'}
                            {d.commitSha ? ` • ${d.commitSha.substring(0, 7)}` : ''}
                          </p>
                          <span className="text-[10px] text-[#7D6963] font-mono mt-1 block">
                            {d.createdAt ? new Date(d.createdAt).toLocaleString() : ''}
                          </span>
                        </button>
                      );
                    })}
                  </div>
                )}
              </Card>
            );
          })()}

          {/* Module 10: Rollback Management & Version Recovery */}
          <Card className="p-4 space-y-4">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2 pb-3 border-b border-[#F3E3D6]">
              <div className="flex items-center gap-2 text-xs font-semibold text-[#1F1614]">
                <RotateCcw className="w-4 h-4 text-[#C2410C]" />
                <span>Rollback &amp; Version Recovery</span>
                <span className="text-[11px] font-mono font-normal px-2 py-0.5 rounded-full bg-[#F5EBE2] text-[#433633] border border-[#ECD8C8]">
                  {rollbackCandidates.filter((c) => c.eligible).length} eligible
                </span>
              </div>

              <Button
                variant="ghost"
                size="xs"
                isLoading={isLoadingRollback}
                onClick={() => activeProject && loadRollbackData(activeProject.id)}
                leftIcon={<RefreshCw className="w-3 h-3" />}
              >
                Refresh Versions
              </Button>
            </div>

            <div className="grid grid-cols-1 lg:grid-cols-2 gap-4 text-xs">
              {/* Restorable Successful Versions */}
              <div className="space-y-2.5">
                <h4 className="text-[11px] font-semibold uppercase tracking-wider text-[#7D6963] font-mono">
                  Preserved Successful Builds
                </h4>
                {rollbackCandidates.length === 0 ? (
                  <div className="p-4 rounded-xl border border-dashed border-[#ECD8C8] bg-[#FFF8F2] text-[#7D6963] font-mono text-[11px]">
                    No successful builds with preserved Docker images yet.
                  </div>
                ) : (
                  <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
                    {rollbackCandidates.map((candidate) => (
                      <div
                        key={candidate.deploymentId}
                        className="p-3 rounded-xl border border-[#ECD8C8] bg-[#FFF8F2] flex items-center justify-between gap-3"
                      >
                        <div className="min-w-0 space-y-1">
                          <div className="flex flex-wrap items-center gap-1.5">
                            <span className="font-mono font-bold text-[#1F1614]">
                              DEP-{candidate.deploymentId.substring(0, 8)}
                            </span>
                            {candidate.active ? (
                              <Badge variant="success" size="xs" dot={true}>
                                Active
                              </Badge>
                            ) : candidate.eligible ? (
                              <Badge variant="blue" size="xs">
                                Ready
                              </Badge>
                            ) : (
                              <Badge variant="neutral" size="xs">
                                Image Missing
                              </Badge>
                            )}
                          </div>
                          <p className="text-[11px] text-[#5C4B46] font-mono truncate">
                            {candidate.commitBranch}
                            {candidate.commitSha ? ` • ${candidate.commitSha.substring(0, 7)}` : ''} • {candidate.dockerImageTag}
                          </p>
                          {candidate.finishedAt && (
                            <span className="text-[10px] text-[#7D6963] font-mono block">
                              Deployed {new Date(candidate.finishedAt).toLocaleString()}
                            </span>
                          )}
                        </div>

                        {candidate.eligible && (
                          <Button
                            variant="secondary"
                            size="xs"
                            isLoading={rollingBackTargetId === candidate.deploymentId}
                            onClick={() => handleRollback(candidate.deploymentId)}
                            leftIcon={<RotateCcw className="w-3 h-3 text-[#C2410C]" />}
                          >
                            Rollback
                          </Button>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Rollback Audit History */}
              <div className="space-y-2.5">
                <h4 className="text-[11px] font-semibold uppercase tracking-wider text-[#7D6963] font-mono">
                  Rollback Audit History
                </h4>
                {rollbackHistory.length === 0 ? (
                  <div className="p-4 rounded-xl border border-dashed border-[#ECD8C8] bg-[#FFF8F2] text-[#7D6963] font-mono text-[11px]">
                    No rollbacks executed for this project yet.
                  </div>
                ) : (
                  <div className="space-y-2 max-h-72 overflow-y-auto pr-1">
                    {rollbackHistory.map((item) => (
                      <div
                        key={item.id}
                        className="p-3 rounded-xl border border-[#ECD8C8] bg-[#FFF8F2] space-y-1"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="font-mono font-semibold text-[#1F1614] text-[11px]">
                            DEP-{item.rollbackDeploymentId.substring(0, 8)} ← DEP-{item.targetDeploymentId.substring(0, 8)}
                          </span>
                          <Badge
                            variant={
                              item.status === 'SUCCEEDED'
                                ? 'success'
                                : item.status === 'FAILED'
                                ? 'danger'
                                : 'warning'
                            }
                            size="xs"
                          >
                            {item.status}
                          </Badge>
                        </div>
                        <p className="text-[11px] text-[#5C4B46] font-mono truncate">
                          {item.dockerImageTag}
                          {item.triggeredByName ? ` • by ${item.triggeredByName}` : ''}
                        </p>
                        {item.errorMessage && (
                          <p className="text-[10px] text-[#B91C1C] font-mono truncate">
                            {item.errorMessage}
                          </p>
                        )}
                        {item.createdAt && (
                          <span className="text-[10px] text-[#7D6963] font-mono block">
                            {new Date(item.createdAt).toLocaleString()}
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          </Card>
        </div>
      )}
    </div>
  );
};
