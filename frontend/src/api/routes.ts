import { apiClient } from './client';
import type { AppRoute, UpdateAppRouteRequest } from '../types/route';

export const routesApi = {
  listRoutes: async (): Promise<AppRoute[]> => {
    const response = await apiClient.get<{ success: boolean; data: AppRoute[] }>(
      '/routes'
    );
    return response.data.data;
  },

  getProjectRoute: async (projectId: string): Promise<AppRoute> => {
    const response = await apiClient.get<{ success: boolean; data: AppRoute }>(
      `/projects/${projectId}/route`
    );
    return response.data.data;
  },

  updateProjectRoute: async (
    projectId: string,
    payload: UpdateAppRouteRequest
  ): Promise<AppRoute> => {
    const response = await apiClient.patch<{ success: boolean; data: AppRoute }>(
      `/projects/${projectId}/route`,
      payload
    );
    return response.data.data;
  },

  syncProjectRoute: async (projectId: string): Promise<AppRoute> => {
    const response = await apiClient.post<{ success: boolean; data: AppRoute }>(
      `/projects/${projectId}/route/sync`
    );
    return response.data.data;
  },
};
