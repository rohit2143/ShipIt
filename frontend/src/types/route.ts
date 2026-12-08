export interface AppRoute {
  id: string;
  projectId: string;
  projectName?: string;
  appIdentifier: string;
  subdomain: string;
  subdomainUrl: string;
  proxyUrl: string;
  directUrl?: string;
  targetPort?: number;
  activeDeploymentId?: string;
  containerId?: string;
  active: boolean;
  httpsEnabled: boolean;
  nginxConfigPath?: string;
  nginxConfigPreview: string;
  lastSyncedAt?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface UpdateAppRouteRequest {
  appIdentifier?: string;
  httpsEnabled?: boolean;
}
