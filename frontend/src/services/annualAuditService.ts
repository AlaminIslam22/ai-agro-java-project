import { apiClient } from './apiClient';
import type { ApiResponse } from '../types/api';
import type { AnnualFarmAudit } from '../types/assetSupply';

export const annualAuditService = {
  async listAudits(farmId: string): Promise<ApiResponse<AnnualFarmAudit[]>> {
    const { data } = await apiClient.get(`/farms/${encodeURIComponent(farmId)}/annual-audits`);
    return data;
  },

  async generateDraft(farmId: string, year: number): Promise<ApiResponse<AnnualFarmAudit>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/annual-audits/draft`,
      null,
      { params: { year } }
    );
    return data;
  },

  async getAudit(farmId: string, auditId: string): Promise<ApiResponse<AnnualFarmAudit>> {
    const { data } = await apiClient.get(
      `/farms/${encodeURIComponent(farmId)}/annual-audits/${encodeURIComponent(auditId)}`
    );
    return data;
  },

  async finalizeAudit(farmId: string, auditId: string): Promise<ApiResponse<AnnualFarmAudit>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/annual-audits/${encodeURIComponent(auditId)}/finalize`
    );
    return data;
  },

  async reopenAudit(farmId: string, auditId: string, reason: string): Promise<ApiResponse<AnnualFarmAudit>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/annual-audits/${encodeURIComponent(auditId)}/reopen`,
      { reason }
    );
    return data;
  },

  async amendAudit(farmId: string, auditId: string, reason: string): Promise<ApiResponse<AnnualFarmAudit>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/annual-audits/${encodeURIComponent(auditId)}/amend`,
      { reason }
    );
    return data;
  },
};
