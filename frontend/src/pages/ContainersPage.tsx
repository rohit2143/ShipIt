import React, { useState, useEffect, useCallback } from 'react';
import { useNavigate } from 'react-router-dom';
import { 
  Activity, 
  Server, 
  Cpu, 
  HardDrive, 
  RefreshCw, 
  Square, 
  ExternalLink, 
  Terminal, 
  ShieldCheck, 
  CheckCircle2, 
  Clock, 
  FolderGit2, 
  Zap,
  Box,
  AlertCircle,
  FileText,
  Globe,
  Copy,
  Check,
  Lock,
  Code2
} from 'lucide-react';
import { useProjects } from '../context/ProjectContext';
import { monitoringApi } from '../api/monitoring';
import { containersApi } from '../api/containers';
import { routesApi } from '../api/routes';
import type { DeploymentHealthReport } from '../types/monitoring';
import type { AppRoute } from '../types/route';
import { Card, CardHeader, CardTitle, CardDescription, CardContent } from '../components/ui/Card';
import { Button } from '../components/ui/Button';
import { Badge } from '../components/ui/Badge';
import { Modal } from '../components/ui/Modal';
import { Skeleton } from '../components/ui/Skeleton';
import { useToast } from '../context/ToastContext';

export const ContainersPage: React.FC = () => {
  const { activeProject, projects, selectProject } = useProjects();
  const navigate = useNavigate();
  const toast = useToast();

  const [healthReport, setHealthReport] = useState<DeploymentHealthReport | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [isRestarting, setIsRestarting] = useState(false);
  const [isStopping, setIsStopping] = useState(false);

  // Container Logs Modal State
  const [isLogsOpen, setIsLogsOpen] = useState(false);
  const [containerLogs, setContainerLogs] = useState('');
  const [isLoadingLogs, setIsLoadingLogs] = useState(false);

  // Module 12: Reverse Proxy & Application URL State
  const [appRoute, setAppRoute] = useState<AppRoute | null>(null);
  const [isLoadingRoute, setIsLoadingRoute] = useState(false);
  const [isSavingRoute, setIsSavingRoute] = useState(false);
  const [isSyncingRoute, setIsSyncingRoute] = useState(false);
  const [slugInput, setSlugInput] = useState('');
  const [httpsToggle, setHttpsToggle] = useState(false);
  const [showNginxConfig, setShowNginxConfig] = useState(false);
  const [copiedKey, setCopiedKey] = useState<'proxy' | 'subdomain' | 'nginx' | null>(null);

  const fetchRoute = useCallback(async () => {
    if (!activeProject) return;
    setIsLoadingRoute(true);
    try {
      const route = await routesApi.getProjectRoute(activeProject.id);
      setAppRoute(route);
      setSlugInput(route.appIdentifier);
      setHttpsToggle(route.httpsEnabled);
    } catch {
      setAppRoute(null);
    } finally {
      setIsLoadingRoute(false);
    }
  }, [activeProject?.id]);

  useEffect(() => {
    fetchRoute();
  }, [fetchRoute, healthReport?.deploymentId, healthReport?.containerRunning]);

  const handleSaveRoute = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!activeProject || isSavingRoute) return;
    setIsSavingRoute(true);
    try {
      const updated = await routesApi.updateProjectRoute(activeProject.id, {
        appIdentifier: slugInput.trim().toLowerCase(),
        httpsEnabled: httpsToggle,
      });
      setAppRoute(updated);
      setSlugInput(updated.appIdentifier);
      setHttpsToggle(updated.httpsEnabled);
      toast.success('Application URL and Nginx configuration updated.');
    } catch {
      toast.error('Failed to update application identifier (must be unique lowercase letters, numbers, hyphens).');
    } finally {
      setIsSavingRoute(false);
    }
  };

  const handleSyncRoute = async () => {
    if (!activeProject || isSyncingRoute) return;
    setIsSyncingRoute(true);
    try {
      const synced = await routesApi.syncProjectRoute(activeProject.id);
      setAppRoute(synced);
      toast.success('Reverse proxy synced to active container port.');
    } catch {
      toast.error('Failed to synchronize reverse proxy route.');
    } finally {
      setIsSyncingRoute(false);
    }
  };

  const handleCopyValue = (key: 'proxy' | 'subdomain' | 'nginx', value?: string) => {
    if (!value) return;
    navigator.clipboard.writeText(value);
    setCopiedKey(key);
    setTimeout(() => setCopiedKey(null), 1800);
  };

  const fetchHealth = useCallback(async (silent = false) => {
    if (!activeProject) return;
    if (!silent) setIsLoading(true);
    try {
      const report = await monitoringApi.getProjectActiveHealth(activeProject.id);
      setHealthReport(report);
    } catch {
      // If 404 or no active deployment, report is null
      setHealthReport(null);
    } finally {
      if (!silent) setIsLoading(false);
    }
  }, [activeProject?.id]);

  useEffect(() => {
    fetchHealth(false);
    const interval = setInterval(() => {
      fetchHealth(true);
    }, 6000);
    return () => clearInterval(interval);
  }, [fetchHealth]);

  const deploymentId = healthReport?.deploymentId;

  const handleRestart = async () => {
    if (!deploymentId) {
      toast.error('No active deployment available to restart.');
      return;
    }

    setIsRestarting(true);
    try {
      await containersApi.restartContainer(deploymentId);
      toast.success('Docker container restarted successfully.');
      await fetchHealth(false);
    } catch {
      toast.error('Failed to restart container.');
    } finally {
      setIsRestarting(false);
    }
  };

  const handleStop = async () => {
    if (!deploymentId) {
      toast.error('No active deployment available to stop.');
      return;
    }

    if (!window.confirm('Are you sure you want to stop this container? Ingress traffic will receive 502/503 errors until restarted.')) {
      return;
    }

    setIsStopping(true);
    try {
      await containersApi.stopContainer(deploymentId);
      toast.info('Docker container stopped.');
      await fetchHealth(false);
    } catch {
      toast.error('Failed to stop container.');
    } finally {
      setIsStopping(false);
    }
  };

  const handleOpenLogs = async () => {
    if (!deploymentId) return;
    setIsLogsOpen(true);
    setIsLoadingLogs(true);
    try {
      const res = await containersApi.getContainerLogs(deploymentId, 150);
      setContainerLogs(res.logs || 'No container output recorded yet.');
    } catch {
      setContainerLogs('Failed to retrieve container logs from Docker engine daemon.');
    } finally {
      setIsLoadingLogs(false);
    }
  };

  const formatUptime = (seconds?: number) => {
    if (!seconds || seconds <= 0) return '0s';
    const hrs = Math.floor(seconds / 3600);
    const mins = Math.floor((seconds % 3600) / 60);
    const secs = seconds % 60;
    if (hrs > 0) return `${hrs}h ${mins}m`;
    if (mins > 0) return `${mins}m ${secs}s`;
    return `${secs}s`;
  };

  if (!activeProject) {
    return (
      <Card className="p-12 text-center space-y-4">
        <div className="w-14 h-14 rounded-2xl bg-[#FDF2E9] border border-[#ECD8C8] flex items-center justify-center mx-auto text-[#C2410C] shadow-sm">
          <FolderGit2 className="w-7 h-7" />
        </div>
        <div>
          <h3 className="text-base font-semibold text-[#1F1614]">No Project Selected</h3>
          <p className="text-xs text-[#5C4B46] max-w-sm mx-auto mt-1">
            Select an active project from the dropdown to inspect its Docker container status, memory limits, and health probes.
          </p>
        </div>
      </Card>
    );
  }

  const isRunning = healthReport?.containerRunning ?? false;
  const metrics = healthReport?.metrics;
  const containerId = healthReport?.containerId || 'Not Allocated';
  const hostPort = healthReport?.hostPort || activeProject.port;
  const availability = healthReport?.availability || 'UNKNOWN';

  return (
    <div className="space-y-6">
      {/* Top Header & Project Selector */}
      <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 pb-2">
        <div>
          <div className="flex items-center gap-2 mb-1">
            <Badge variant="cyan" dot={true}>
              Docker Engine Live
            </Badge>
            <span className="text-xs text-[#7D6963] font-mono">Module 7 & 9 Connected</span>
          </div>
          <h1 className="text-2xl font-bold tracking-tight text-[#1F1614] flex items-center gap-2">
            Active Containers & Telemetry
          </h1>
          <p className="text-xs text-[#5C4B46] mt-1">
            Real-time Docker daemon virtualization, actuator probes, and hardware utilization metrics.
          </p>
        </div>

        {projects.length > 1 && (
          <div className="flex items-center gap-2 bg-white border border-[#ECD8C8] rounded-xl px-3 py-1.5 text-xs shadow-sm">
            <Box className="w-4 h-4 text-[#C2410C]" />
            <select
              value={activeProject.id}
              onChange={(e) => selectProject(e.target.value)}
              className="bg-transparent text-[#1F1614] font-medium focus:outline-none cursor-pointer pr-2"
            >
              {projects.map((p) => (
                <option key={p.id} value={p.id} className="bg-white text-[#1F1614]">
                  {p.name}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {isLoading && !healthReport ? (
        <Card className="p-8 space-y-4">
          <Skeleton className="h-8 w-1/3" />
          <div className="grid grid-cols-1 sm:grid-cols-4 gap-4">
            <Skeleton className="h-24 w-full" />
            <Skeleton className="h-24 w-full" />
            <Skeleton className="h-24 w-full" />
            <Skeleton className="h-24 w-full" />
          </div>
        </Card>
      ) : !healthReport || !healthReport.deploymentId ? (
        /* Empty State: No live deployment */
        <Card className="p-12 text-center space-y-4">
          <div className="w-14 h-14 rounded-2xl bg-[#FDF2E9] border border-[#ECD8C8] flex items-center justify-center mx-auto text-[#C2410C] shadow-sm">
            <Server className="w-7 h-7" />
          </div>
          <div className="space-y-1">
            <h3 className="text-base font-semibold text-[#1F1614]">No Active Container</h3>
            <p className="text-xs text-[#5C4B46] max-w-sm mx-auto">
              Project &quot;<span className="text-[#1F1614] font-semibold">{activeProject.name}</span>&quot; does not currently have a running container deployment.
            </p>
          </div>
          <Button
            onClick={() => navigate('/deployments')}
            variant="primary"
            size="md"
            leftIcon={<Zap className="w-4 h-4" />}
          >
            Go to Deployments
          </Button>
        </Card>
      ) : (
        /* Main Container Control Deck */
        <Card className="relative overflow-hidden">
          <div className="absolute top-0 left-0 right-0 h-[2px] bg-gradient-to-r from-transparent via-[#C2410C] to-transparent" />
          <CardHeader className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 pb-4 border-b border-[#F3E3D6]">
            <div className="space-y-1.5">
              <div className="flex flex-wrap items-center gap-2.5">
                <span
                  className={`w-2.5 h-2.5 rounded-full ${
                    isRunning
                      ? 'bg-[#16A34A] shadow-[0_0_8px_rgba(22,163,74,0.5)] animate-pulse'
                      : 'bg-[#DC2626] shadow-[0_0_8px_rgba(220,38,38,0.5)]'
                  }`}
                />
                <h2 className="text-base font-bold text-[#1F1614] font-mono tracking-tight">
                  shipit-c-{activeProject.name.toLowerCase().replace(/[^a-z0-9]/g, '-')}-{hostPort || '8080'}
                </h2>
                <span className="px-2 py-0.5 rounded text-[10px] bg-[#F5EBE2] font-mono border border-[#ECD8C8] text-[#4E1A35]">
                  ID: {containerId.substring(0, 12)}
                </span>
                <Badge
                  variant={
                    availability === 'HEALTHY'
                      ? 'success'
                      : availability === 'DEGRADED'
                      ? 'warning'
                      : availability === 'STOPPED'
                      ? 'neutral'
                      : 'danger'
                  }
                >
                  {availability}
                </Badge>
              </div>
              <p className="text-xs text-[#5C4B46] font-mono">
                Deployment:{' '}
                <span className="text-[#1F1614] font-semibold">
                  DEP-{deploymentId?.substring(0, 8)}
                </span>{' '}
                • Restarts:{' '}
                <span className="text-[#C2410C] font-bold">
                  {metrics?.restartCount ?? 0}
                </span>{' '}
                • Consecutive Failures:{' '}
                <span className="text-[#1F1614] font-semibold">
                  {healthReport.consecutiveFailures}
                </span>
              </p>
            </div>

            <div className="flex items-center gap-2 w-full sm:w-auto">
              <Button
                onClick={handleRestart}
                isLoading={isRestarting}
                variant="secondary"
                size="sm"
                leftIcon={<RefreshCw className={`w-3.5 h-3.5 ${isRestarting ? 'animate-spin' : ''}`} />}
              >
                Restart
              </Button>

              {isRunning ? (
                <Button
                  onClick={handleStop}
                  isLoading={isStopping}
                  variant="danger"
                  size="sm"
                  leftIcon={<Square className="w-3.5 h-3.5" />}
                >
                  Stop
                </Button>
              ) : (
                <Button
                  onClick={handleRestart}
                  variant="primary"
                  size="sm"
                  leftIcon={<RefreshCw className="w-3.5 h-3.5" />}
                >
                  Start
                </Button>
              )}

              <Button
                onClick={handleOpenLogs}
                variant="ghost"
                size="sm"
                leftIcon={<FileText className="w-3.5 h-3.5 text-[#5C4B46]" />}
              >
                Docker Logs
              </Button>

              <Button
                onClick={() => navigate('/deployments')}
                variant="ghost"
                size="sm"
                leftIcon={<Terminal className="w-3.5 h-3.5 text-[#5C4B46]" />}
              >
                Pipeline
              </Button>
            </div>
          </CardHeader>

          {/* Telemetry Metric Grid */}
          <CardContent className="p-5">
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
              {/* Health Probe */}
              <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] flex flex-col justify-between">
                <div>
                  <span className="text-[#5C4B46] text-[11px] font-medium flex items-center gap-1.5 mb-1.5">
                    <Activity className="w-3.5 h-3.5 text-[#15803D]" />
                    <span>Readiness Probe</span>
                  </span>
                  <div className="text-[#15803D] font-bold text-sm tracking-tight flex items-center gap-1.5 font-mono">
                    {healthReport.httpProbePassed ? (
                      <>
                        <span>UP (HTTP {healthReport.httpStatus || 200})</span>
                        <CheckCircle2 className="w-3.5 h-3.5" />
                      </>
                    ) : (
                      <span className="text-[#B91C1C] flex items-center gap-1">
                        <AlertCircle className="w-3.5 h-3.5" />
                        <span>FAIL ({healthReport.httpStatus ? `HTTP ${healthReport.httpStatus}` : 'OFFLINE'})</span>
                      </span>
                    )}
                  </div>
                </div>
                <div className="mt-3 text-[10px] text-[#7D6963] font-mono flex items-center justify-between border-t border-[#F3E3D6] pt-2">
                  <span>/actuator/health</span>
                  <span>{new Date(healthReport.lastCheckedAt).toLocaleTimeString()}</span>
                </div>
              </div>

              {/* Host Port Binding */}
              <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] flex flex-col justify-between">
                <div>
                  <span className="text-[#5C4B46] text-[11px] font-medium flex items-center gap-1.5 mb-1.5">
                    <Server className="w-3.5 h-3.5 text-[#1D4ED8]" />
                    <span>Host Port Binding</span>
                  </span>
                  <div className="text-[#1F1614] font-mono font-bold text-sm tracking-tight flex items-center gap-1.5">
                    <span>{hostPort || 'Unassigned'} : 8080/TCP</span>
                    {hostPort && (
                      <a
                        href={`http://localhost:${hostPort}`}
                        target="_blank"
                        rel="noreferrer"
                        className="text-[#1D4ED8] hover:text-[#1E40AF] transition-colors"
                        title="Open container endpoint"
                      >
                        <ExternalLink className="w-3.5 h-3.5" />
                      </a>
                    )}
                  </div>
                </div>
                <div className="mt-3 text-[10px] text-[#7D6963] font-mono flex items-center justify-between border-t border-[#F3E3D6] pt-2">
                  <span className="text-[#1D4ED8]">localhost:{hostPort || 8080}</span>
                  <span>Collision-free</span>
                </div>
              </div>

              {/* Memory Allocation */}
              <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] flex flex-col justify-between">
                <div>
                  <span className="text-[#5C4B46] text-[11px] font-medium flex items-center gap-1.5 mb-1.5">
                    <HardDrive className="w-3.5 h-3.5 text-[#4E1A35]" />
                    <span>Memory Allocation</span>
                  </span>
                  <div className="text-[#1F1614] font-mono font-bold text-sm tracking-tight">
                    {metrics?.memoryUsageFormatted || '0B / 512 MB'}
                  </div>
                </div>
                <div className="mt-3 border-t border-[#F3E3D6] pt-2 space-y-1.5">
                  <div className="w-full bg-[#F5EBE2] h-1.5 rounded-full overflow-hidden border border-[#ECD8C8]">
                    <div
                      className="bg-gradient-to-r from-[#C2410C] to-[#4E1A35] h-full rounded-full transition-all duration-500"
                      style={{ width: `${Math.min(100, Math.max(0, metrics?.memoryPercent ?? 0))}%` }}
                    />
                  </div>
                  <div className="text-[10px] text-[#7D6963] font-mono flex justify-between">
                    <span>Usage: {metrics?.memoryPercent?.toFixed(1) ?? '0.0'}%</span>
                    <span>Limit: 512 MB</span>
                  </div>
                </div>
              </div>

              {/* CPU & PIDs */}
              <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] flex flex-col justify-between">
                <div>
                  <span className="text-[#5C4B46] text-[11px] font-medium flex items-center gap-1.5 mb-1.5">
                    <Cpu className="w-3.5 h-3.5 text-[#B45309]" />
                    <span>CPU & Process Threads</span>
                  </span>
                  <div className="text-[#1F1614] font-mono font-bold text-sm tracking-tight">
                    {metrics?.cpuPercent?.toFixed(1) ?? '0.0'}% • {metrics?.pidsCount ?? 0} PIDs
                  </div>
                </div>
                <div className="mt-3 text-[10px] text-[#7D6963] font-mono flex items-center justify-between border-t border-[#F3E3D6] pt-2">
                  <span className="flex items-center gap-1">
                    <Clock className="w-3 h-3 text-[#7D6963]" />
                    Uptime: {formatUptime(metrics?.uptimeSeconds)}
                  </span>
                  <span>cgroups v2</span>
                </div>
              </div>
            </div>
          </CardContent>
        </Card>
      )}

      {/* Module 12: Reverse Proxy & Application URLs */}
      <Card className="overflow-hidden">
        <CardHeader className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-[#F3E3D6] bg-[#FFF8F2]">
          <div className="flex items-center gap-3">
            <div className="w-9 h-9 rounded-xl bg-[#4E1A35] text-white flex items-center justify-center shadow-sm">
              <Globe className="w-4 h-4" />
            </div>
            <div>
              <div className="flex items-center gap-2 flex-wrap">
                <CardTitle className="text-sm font-bold text-[#1F1614]">
                  Application URLs & Reverse Proxy
                </CardTitle>
                {appRoute && (
                  <Badge variant={appRoute.active ? 'success' : 'neutral'} size="xs">
                    {appRoute.active ? 'ROUTING ACTIVE' : 'ROUTE OFFLINE (503)'}
                  </Badge>
                )}
                {appRoute?.httpsEnabled && (
                  <Badge variant="purple" size="xs">
                    HTTPS / TLS READY
                  </Badge>
                )}
              </div>
              <CardDescription className="text-xs text-[#7D6963]">
                Managed subdomain routing, local gateway proxy, and generated Nginx virtual-host config
              </CardDescription>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <Button
              variant="secondary"
              size="xs"
              onClick={handleSyncRoute}
              isLoading={isSyncingRoute}
              leftIcon={<RefreshCw className={`w-3 h-3 ${isSyncingRoute ? 'animate-spin' : ''}`} />}
            >
              Sync Route
            </Button>
            <Button
              variant="ghost"
              size="xs"
              onClick={() => setShowNginxConfig((prev) => !prev)}
              leftIcon={<Code2 className="w-3.5 h-3.5 text-[#4E1A35]" />}
            >
              {showNginxConfig ? 'Hide Nginx Config' : 'Nginx Config'}
            </Button>
          </div>
        </CardHeader>

        <CardContent className="p-5 space-y-4">
          {isLoadingRoute && !appRoute ? (
            <Skeleton className="h-24 w-full" />
          ) : appRoute ? (
            <>
              {/* URL Summary Tiles */}
              <div className="grid grid-cols-1 lg:grid-cols-3 gap-3">
                {/* Local Gateway Proxy URL */}
                <div className="p-3.5 rounded-xl bg-[#FDF2E9] border border-[#ECD8C8] space-y-1.5">
                  <div className="flex items-center justify-between text-[11px] font-semibold text-[#4E1A35]">
                    <span>Local Gateway Proxy URL</span>
                    <button
                      type="button"
                      onClick={() => handleCopyValue('proxy', appRoute.proxyUrl)}
                      className="text-[#7D6963] hover:text-[#1F1614] cursor-pointer"
                      title="Copy Gateway URL"
                    >
                      {copiedKey === 'proxy' ? <Check className="w-3.5 h-3.5 text-[#15803D]" /> : <Copy className="w-3.5 h-3.5" />}
                    </button>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-mono text-[#1F1614] truncate">{appRoute.proxyUrl}</span>
                    {appRoute.active && (
                      <a
                        href={appRoute.proxyUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1 text-[11px] font-semibold text-[#C2410C] hover:underline shrink-0"
                      >
                        Open
                        <ExternalLink className="w-3 h-3" />
                      </a>
                    )}
                  </div>
                </div>

                {/* Assigned Subdomain */}
                <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] space-y-1.5">
                  <div className="flex items-center justify-between text-[11px] font-semibold text-[#5C4B46]">
                    <span>Assigned Subdomain</span>
                    <button
                      type="button"
                      onClick={() => handleCopyValue('subdomain', appRoute.subdomainUrl)}
                      className="text-[#7D6963] hover:text-[#1F1614] cursor-pointer"
                      title="Copy Subdomain URL"
                    >
                      {copiedKey === 'subdomain' ? <Check className="w-3.5 h-3.5 text-[#15803D]" /> : <Copy className="w-3.5 h-3.5" />}
                    </button>
                  </div>
                  <div className="text-xs font-mono text-[#1F1614] truncate flex items-center gap-1.5">
                    {appRoute.httpsEnabled && <Lock className="w-3 h-3 text-[#4E1A35] shrink-0" />}
                    <span className="truncate">{appRoute.subdomainUrl}</span>
                  </div>
                </div>

                {/* Upstream Port Target */}
                <div className="p-3.5 rounded-xl bg-[#FFF8F2] border border-[#ECD8C8] space-y-1.5">
                  <span className="text-[11px] font-semibold text-[#5C4B46] block">
                    Container Upstream Target
                  </span>
                  <div className="text-xs font-mono text-[#1F1614] flex items-center justify-between gap-2">
                    <span>
                      {appRoute.targetPort ? `127.0.0.1:${appRoute.targetPort}` : 'Not Mapped'}
                    </span>
                    {appRoute.directUrl && appRoute.active && (
                      <a
                        href={appRoute.directUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="text-[11px] text-[#7D6963] hover:text-[#C2410C] inline-flex items-center gap-1"
                      >
                        Direct
                        <ExternalLink className="w-3 h-3" />
                      </a>
                    )}
                  </div>
                </div>
              </div>

              {/* Subdomain Slug & HTTPS Form */}
              <form
                onSubmit={handleSaveRoute}
                className="flex flex-col sm:flex-row items-stretch sm:items-center justify-between gap-3 pt-1"
              >
                <div className="flex flex-wrap items-center gap-2.5 flex-1">
                  <label className="text-xs font-medium text-[#5C4B46] shrink-0">
                    App Identifier:
                  </label>
                  <input
                    type="text"
                    value={slugInput}
                    onChange={(e) => setSlugInput(e.target.value)}
                    placeholder="my-app"
                    className="px-3 py-1.5 rounded-lg border border-[#ECD8C8] bg-white text-xs font-mono text-[#1F1614] focus:outline-none focus:border-[#C2410C] min-w-[180px]"
                  />
                  <label className="inline-flex items-center gap-1.5 text-xs text-[#5C4B46] cursor-pointer select-none">
                    <input
                      type="checkbox"
                      checked={httpsToggle}
                      onChange={(e) => setHttpsToggle(e.target.checked)}
                      className="rounded border-[#ECD8C8] accent-[#4E1A35]"
                    />
                    <span>Enable HTTPS/TLS in Nginx config</span>
                  </label>
                </div>

                <Button
                  type="submit"
                  variant="secondary"
                  size="xs"
                  isLoading={isSavingRoute}
                >
                  Save Route Settings
                </Button>
              </form>

              {/* Generated Nginx Server Block */}
              {showNginxConfig && (
                <div className="space-y-2 pt-2">
                  <div className="flex items-center justify-between text-[11px] text-[#7D6963] font-mono">
                    <span>{appRoute.nginxConfigPath || `${appRoute.appIdentifier}.conf`}</span>
                    <button
                      type="button"
                      onClick={() => handleCopyValue('nginx', appRoute.nginxConfigPreview)}
                      className="inline-flex items-center gap-1 text-[#4E1A35] hover:underline cursor-pointer"
                    >
                      {copiedKey === 'nginx' ? <Check className="w-3 h-3 text-[#15803D]" /> : <Copy className="w-3 h-3" />}
                      {copiedKey === 'nginx' ? 'Copied' : 'Copy Config'}
                    </button>
                  </div>
                  <pre className="p-3.5 rounded-xl bg-[#1A1015] border border-[#4E1A35]/30 text-[#F5EBE2] font-mono text-[11px] overflow-x-auto leading-relaxed">
                    {appRoute.nginxConfigPreview}
                  </pre>
                </div>
              )}
            </>
          ) : (
            <p className="text-xs text-[#7D6963]">
              Reverse proxy metadata unavailable. Ensure backend is running.
            </p>
          )}
        </CardContent>
      </Card>

      {/* Network & Security Architecture Spec */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {/* Isolation & Container Security */}
        <Card className="p-4 space-y-3">
          <div className="flex items-center gap-2 text-xs font-semibold text-[#1F1614]">
            <ShieldCheck className="w-4 h-4 text-[#15803D]" />
            <span>Process Isolation & Sandbox</span>
          </div>
          <p className="text-xs text-[#5C4B46] leading-relaxed">
            All workload containers run inside rootless Docker namespaces with dropped Linux capabilities (<code className="font-mono text-[#4E1A35] font-semibold">CAP_DROP ALL</code>), read-only root filesystems where applicable, and dynamic ephemeral port assignments.
          </p>
          <div className="flex flex-wrap gap-2 pt-1">
            <Badge variant="purple" size="xs">Rootless UID 10001</Badge>
            <Badge variant="blue" size="xs">Seccomp Profile</Badge>
            <Badge variant="cyan" size="xs">No New Privileges</Badge>
          </div>
        </Card>

        {/* Dynamic Ingress Routing */}
        <Card className="p-4 space-y-3">
          <div className="flex items-center gap-2 text-xs font-semibold text-[#1F1614]">
            <Zap className="w-4 h-4 text-[#B45309]" />
            <span>Dynamic Ingress & Zero-Downtime</span>
          </div>
          <p className="text-xs text-[#5C4B46] leading-relaxed">
            When a new deployment succeeds, traffic switches seamlessly from the predecessor container once the readiness probe returns <code className="font-mono text-[#15803D] font-semibold">HTTP 200</code>. Stale containers are drained with a 30-second graceful grace period.
          </p>
          <div className="flex flex-wrap gap-2 pt-1">
            <Badge variant="success" size="xs">Zero-Downtime</Badge>
            <Badge variant="warning" size="xs">30s Grace Drain</Badge>
            <Badge variant="neutral" size="xs">Keepalive 65s</Badge>
          </div>
        </Card>
      </div>

      {/* Docker Logs Inspection Modal */}
      <Modal
        isOpen={isLogsOpen}
        onClose={() => setIsLogsOpen(false)}
        title={
          <div className="flex items-center gap-2">
            <Terminal className="w-4 h-4 text-[#C2410C]" />
            <span>Docker Engine Container Logs (stdout/stderr)</span>
          </div>
        }
        size="lg"
      >
        <div className="space-y-3">
          <div className="flex items-center justify-between text-xs text-[#5C4B46] font-mono">
            <span>Container: {containerId.substring(0, 12)}</span>
            <Button
              variant="ghost"
              size="xs"
              onClick={handleOpenLogs}
              isLoading={isLoadingLogs}
              leftIcon={<RefreshCw className="w-3 h-3" />}
            >
              Refresh
            </Button>
          </div>

          <div className="p-3 rounded-xl bg-[#1B1117] border border-[#4E1A35]/30 font-mono text-[11px] text-[#FDF2E9] max-h-[400px] overflow-y-auto whitespace-pre-wrap select-text terminal-scanlines">
            {isLoadingLogs ? (
              <div className="py-8 text-center text-[#B89CA8] font-mono">
                Streaming container logs from Docker daemon...
              </div>
            ) : (
              containerLogs
            )}
          </div>

          <div className="flex justify-end pt-2">
            <Button
              variant="secondary"
              size="sm"
              onClick={() => setIsLogsOpen(false)}
            >
              Close
            </Button>
          </div>
        </div>
      </Modal>
    </div>
  );
};
