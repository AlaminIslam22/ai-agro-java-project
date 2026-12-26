import { apiClient } from './apiClient';
import type { ApiResponse } from '../types/api';
import type { FieldCost, FieldCostComparisonItem, FieldCostSummary } from '../types/assetSupply';

export const fieldCostService = {
  async getCategories(): Promise<ApiResponse<string[]>> {
    const { data } = await apiClient.get('/field-costs/categories');
    return data;
  },

  async listCosts(
    farmId: string,
    fieldId: string,
    params?: { category?: string; year?: number; month?: number; q?: string; includeDeleted?: boolean }
  ): Promise<ApiResponse<FieldCost[]>> {
    const { data } = await apiClient.get(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/costs`,
      { params }
    );
    return data;
  },

  async createCost(
    farmId: string,
    fieldId: string,
    payload: {
      title: string;
      category: string;
      amount: number | string;
      currency?: string;
      costDate: string;
      description?: string;
    }
  ): Promise<ApiResponse<FieldCost>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/costs`,
      payload
    );
    return data;
  },

  async updateCost(
    farmId: string,
    fieldId: string,
    costId: string,
    payload: {
      title: string;
      category: string;
      amount: number | string;
      currency?: string;
      costDate: string;
      description?: string;
    }
  ): Promise<ApiResponse<FieldCost>> {
    const { data } = await apiClient.put(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/costs/${encodeURIComponent(costId)}`,
      payload
    );
    return data;
  },

  async deleteCost(farmId: string, fieldId: string, costId: string, reason?: string): Promise<ApiResponse<FieldCost>> {
    const { data } = await apiClient.delete(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/costs/${encodeURIComponent(costId)}`,
      { params: reason ? { reason } : undefined }
    );
    return data;
  },

  async getSummary(farmId: string, fieldId: string, year?: number): Promise<ApiResponse<FieldCostSummary>> {
    const { data } = await apiClient.get(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/costs/summary`,
      { params: year ? { year } : undefined }
    );
    return data;
  },

  async getFarmComparison(farmId: string, year?: number): Promise<ApiResponse<FieldCostComparisonItem[]>> {
    const { data } = await apiClient.get(`/farms/${encodeURIComponent(farmId)}/costs/comparison`, {
      params: year ? { year } : undefined,
    });
    return data;
  },
};
