import { apiClient } from './apiClient';
import type { ApiResponse } from '../types/api';
import type {
  AssetCatalogItem,
  AssetCategory,
  AssetConfirmationStatus,
  AssetOrder,
  AssetOrderPriority,
  AssetOrderStatus,
} from '../types/assetSupply';

export const assetService = {
  async getCategories(): Promise<ApiResponse<AssetCategory[]>> {
    const { data } = await apiClient.get('/assets/categories');
    return data;
  },

  async searchCatalog(params?: { categoryId?: string; q?: string }): Promise<ApiResponse<AssetCatalogItem[]>> {
    const { data } = await apiClient.get('/assets/catalog', { params });
    return data;
  },

  async createOrder(
    farmId: string,
    fieldId: string,
    payload: {
      items: Array<{ assetId: string; quantity: number; unit: string; description?: string }>;
      priority: AssetOrderPriority;
      requiredDate?: string;
      idempotencyKey?: string;
    }
  ): Promise<ApiResponse<AssetOrder>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/asset-orders`,
      payload
    );
    return data;
  },

  async listFieldOrders(
    farmId: string,
    fieldId: string,
    status?: AssetOrderStatus | ''
  ): Promise<ApiResponse<AssetOrder[]>> {
    const { data } = await apiClient.get(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/asset-orders`,
      { params: status ? { status } : undefined }
    );
    return data;
  },

  async listFarmOrders(farmId: string, status?: AssetOrderStatus | ''): Promise<ApiResponse<AssetOrder[]>> {
    const { data } = await apiClient.get(`/farms/${encodeURIComponent(farmId)}/asset-orders`, {
      params: status ? { status } : undefined,
    });
    return data;
  },

  async updateOrderStatus(
    farmId: string,
    orderId: string,
    payload: {
      targetStatus: AssetOrderStatus;
      message?: string;
      supplyDate?: string;
      itemUpdates?: Array<{ itemId: string; approvedQuantity?: number; suppliedQuantity?: number }>;
    }
  ): Promise<ApiResponse<AssetOrder>> {
    const { data } = await apiClient.patch(
      `/farms/${encodeURIComponent(farmId)}/asset-orders/${encodeURIComponent(orderId)}/status`,
      payload
    );
    return data;
  },

  async confirmReceipt(
    farmId: string,
    fieldId: string,
    orderId: string,
    payload: {
      assetItemId: string;
      status: AssetConfirmationStatus;
      quantity?: number;
      note?: string;
    }
  ): Promise<ApiResponse<AssetOrder>> {
    const { data } = await apiClient.post(
      `/farms/${encodeURIComponent(farmId)}/fields/${encodeURIComponent(fieldId)}/asset-orders/${encodeURIComponent(orderId)}/confirmations`,
      payload
    );
    return data;
  },
};
