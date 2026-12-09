import { apiClient, tokenStorage } from './client';
import type { 
  Deployment, 
  DeploymentLogEntry,
  RollbackCandidate,
  RollbackHistoryEntry,
  DeploymentDiagnosis
} from '../types/deployment';

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  page: number;
  size: number;
  first: boolean;
  last: boolean;
  empty: boolean;
}

export interface TriggerDeploymentParams {
  branch?: string;
  commitSha?: string;
}

export const deploymentsApi = {
  // Trigger a new manual deployment for a project
  triggerDeployment: async (projectId: string, params?: TriggerDeploymentParams): Promise<Deployment> => {
    const response = await apiClient.post<{ success: boolean; data: Deployment }>(
      `/projects/${projectId}/deployments`,
      params || {}
    );
    return response.data.data;
  },

  // Get paginated deployments for a project
  getProjectDeployments: async (
    projectId: string, 
    page = 0, 
    size = 20
  ): Promise<PageResponse<Deployment>> => {
    const response = await apiClient.get<{ success: boolean; data: PageResponse<Deployment> }>(
      `/projects/${projectId}/deployments?page=${page}&size=${size}`
    );
    return response.data.data;
  },

  // Get details of a single deployment
  getDeployment: async (id: string): Promise<Deployment> => {
    const response = await apiClient.get<{ success: boolean; data: Deployment }>(
      `/deployments/${id}`
    );
    return response.data.data;
  },

  // Cancel an in-progress deployment
  cancelDeployment: async (id: string): Promise<Deployment> => {
    const response = await apiClient.post<{ success: boolean; data: Deployment }>(
      `/deployments/${id}/cancel`
    );
    return response.data.data;
  },

  // Retry a deployment
  retryDeployment: async (id: string): Promise<Deployment> => {
    const response = await apiClient.post<{ success: boolean; data: Deployment }>(
      `/deployments/${id}/retry`
    );
    return response.data.data;
  },

  // List rollback-eligible successful deployments
  getRollbackCandidates: async (projectId: string): Promise<RollbackCandidate[]> => {
    const response = await apiClient.get<{ success: boolean; data: RollbackCandidate[] }>(
      `/projects/${projectId}/rollbacks/candidates`
    );
    return response.data.data;
  },

  // List rollback audit history for a project
  getRollbackHistory: async (projectId: string): Promise<RollbackHistoryEntry[]> => {
    const response = await apiClient.get<{ success: boolean; data: RollbackHistoryEntry[] }>(
      `/projects/${projectId}/rollbacks`
    );
    return response.data.data;
  },

  // Rollback to a previous successful deployment
  rollbackToDeployment: async (deploymentId: string, reason?: string): Promise<Deployment> => {
    const response = await apiClient.post<{ success: boolean; data: Deployment }>(
      `/deployments/${deploymentId}/rollback`,
      reason ? { reason } : {}
    );
    return response.data.data;
  },

  // Get deterministic Deployment Doctor root-cause diagnosis
  getDeploymentDiagnosis: async (id: string, includeAi = false): Promise<DeploymentDiagnosis> => {
    const query = includeAi ? '?includeAi=true' : '';
    const response = await apiClient.get<{ success: boolean; data: DeploymentDiagnosis }>(
      `/deployments/${id}/diagnosis${query}`
    );
    return response.data.data;
  },

  // Get historical logs (single page)
  getHistoricalLogs: async (
    id: string, 
    stage?: string, 
    since?: number,
    page = 0,
    size = 500
  ): Promise<{ logs: DeploymentLogEntry[]; totalLines: number; hasMore: boolean }> => {
    const params = new URLSearchParams();
    if (stage) params.append('stage', stage);
    if (since !== undefined) params.append('since', since.toString());
    params.append('page', page.toString());
    params.append('size', size.toString());
    const query = `?${params.toString()}`;
    const response = await apiClient.get<{ 
      success: boolean; 
      data: { logs: DeploymentLogEntry[]; totalLines: number; hasMore: boolean } 
    }>(`/deployments/${id}/logs/history${query}`);
    return response.data.data;
  },

  // Fetch all persisted historical log pages for a deployment
  getAllHistoricalLogs: async (
    id: string,
    stage?: string
  ): Promise<DeploymentLogEntry[]> => {
    const collected: DeploymentLogEntry[] = [];
    const seenSeq = new Set<number>();
    let page = 0;
    const maxPages = 20; // up to 10,000 log lines

    while (page < maxPages) {
      const res = await deploymentsApi.getHistoricalLogs(id, stage, undefined, page, 500);
      for (const entry of res.logs || []) {
        if (!seenSeq.has(entry.sequenceNumber)) {
          seenSeq.add(entry.sequenceNumber);
          collected.push(entry);
        }
      }
      if (!res.hasMore || !res.logs || res.logs.length === 0) {
        break;
      }
      page += 1;
    }

    return collected.sort((a, b) => a.sequenceNumber - b.sequenceNumber);
  },

  // Download raw log URL
  getDownloadLogsUrl: (id: string): string => {
    return `/api/v1/deployments/${id}/logs/download`;
  },

  // Stream logs in real-time via SSE
  streamLogs: (
    id: string,
    callbacks: {
      onConnected?: (data: { deploymentId: string; status?: string; message: string }) => void;
      onLog?: (log: DeploymentLogEntry) => void;
      onStatus?: (status: string, message: string) => void;
      onComplete?: (finalStatus: string) => void;
      onError?: (err: Event | Error) => void;
    }
  ): (() => void) => {
    const token = tokenStorage.getAccessToken();
    const url = `/api/v1/deployments/${id}/logs/stream${token ? `?token=${encodeURIComponent(token)}` : ''}`;
    
    const eventSource = new EventSource(url);

    eventSource.addEventListener('connected', (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data);
        callbacks.onConnected?.(data);
      } catch {
        // silent
      }
    });

    eventSource.addEventListener('log', (e: MessageEvent) => {
      try {
        const log = JSON.parse(e.data);
        callbacks.onLog?.(log);
      } catch {
        // silent
      }
    });

    eventSource.addEventListener('status', (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data);
        callbacks.onStatus?.(data.status, data.message);
      } catch {
        // silent
      }
    });

    eventSource.addEventListener('complete', (e: MessageEvent) => {
      try {
        const data = JSON.parse(e.data);
        callbacks.onComplete?.(data.finalStatus);
      } catch {
        // silent
      }
      eventSource.close();
    });

    eventSource.onerror = (err) => {
      callbacks.onError?.(err);
    };

    return () => {
      eventSource.close();
    };
  },
};
