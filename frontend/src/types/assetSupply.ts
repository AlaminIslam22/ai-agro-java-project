export interface AssetCategory {
  categoryId: string;
  name: string;
  icon: string;
  description: string;
  sortOrder: number;
}

export interface AssetCatalogItem {
  assetId: string;
  categoryId: string;
  categoryName: string;
  name: string;
  description: string;
  imageRef?: string | null;
  icon: string;
  defaultUnit: string;
  allowedUnits: string[];
  active: boolean;
}

export type AssetOrderStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'PROCESSING'
  | 'PARTIALLY_SENT'
  | 'SENT'
  | 'CANCELLED'
  | 'REJECTED';

export type AssetConfirmationStatus = 'RECEIVED' | 'NOT_RECEIVED' | 'RETURNED';
export type AssetOrderPriority = 'NORMAL' | 'URGENT';

export interface AssetOrderItem {
  itemId: string;
  assetId: string;
  assetName: string;
  categoryId: string;
  imageRef?: string | null;
  unit: string;
  description?: string;
  requestedQuantity: number;
  approvedQuantity: number;
  suppliedQuantity: number;
  receivedQuantity: number;
  notReceivedQuantity: number;
  returnedQuantity: number;
  outstandingQuantity: number;
}

export interface AssetOrderStatusHistory {
  historyId: string;
  orderId: string;
  fromStatus?: AssetOrderStatus | null;
  toStatus?: AssetOrderStatus | null;
  message: string;
  actorUid: string;
  actorRole: string;
  createdAt: string;
}

export interface AssetSupplyConfirmation {
  confirmationId: string;
  orderId: string;
  assetItemId: string;
  assetName: string;
  status: AssetConfirmationStatus;
  quantity: number;
  farmerUid: string;
  note?: string;
  confirmedAt: string;
}

export interface AssetOrder {
  orderId: string;
  farmId: string;
  farmName: string;
  fieldId: string;
  fieldName: string;
  farmerId: string;
  farmerName?: string;
  priority: AssetOrderPriority;
  requiredDate?: string;
  status: AssetOrderStatus;
  latestMessage?: string;
  suppliedAt?: string;
  items: AssetOrderItem[];
  history: AssetOrderStatusHistory[];
  confirmations: AssetSupplyConfirmation[];
  createdAt: string;
  updatedAt: string;
  version: number;
}

export interface FieldCost {
  costId: string;
  farmId: string;
  fieldId: string;
  fieldName?: string;
  title: string;
  category: string;
  amount: number | string;
  currency: string;
  costDate: string;
  description?: string;
  createdBy: string;
  createdAt: string;
  updatedBy?: string;
  updatedAt: string;
  deleted: boolean;
  deletionReason?: string;
  version: number;
}

export interface FieldCostSummary {
  farmId: string;
  fieldId: string;
  currency: string;
  totalCost: number | string;
  currentMonthCost: number | string;
  costCount: number;
  categoryTotals: Record<string, number | string>;
  monthlyTotals: Record<string, number | string>;
  yearlyTotals: Record<string, number | string>;
}

export interface FieldCostComparisonItem {
  fieldId: string;
  fieldName: string;
  totalCost: number | string;
  costCount: number;
  currency: string;
}

export type AnnualAuditStatus = 'DRAFT' | 'FINALIZED' | 'REOPENED' | 'AMENDED';

export interface AnnualAuditFieldSnapshot {
  fieldId: string;
  fieldName: string;
  orderCount: number;
  requestedQuantity: number;
  approvedQuantity: number;
  suppliedQuantity: number;
  receivedQuantity: number;
  notReceivedQuantity: number;
  returnedQuantity: number;
  outstandingQuantity: number;
  totalCost: number | string;
  categoryTotals: Record<string, number | string>;
  monthlyTotals: Record<string, number | string>;
  orderIds: string[];
  costIds: string[];
}

export interface AnnualFarmAudit {
  auditId: string;
  farmId: string;
  farmName: string;
  reportingYear: number;
  reportingPeriodStart: string;
  reportingPeriodEnd: string;
  periodBasis: string;
  status: AnnualAuditStatus;
  version: number;
  previousAuditId?: string;
  amendmentReason?: string;
  reopenReason?: string;
  generatedAt: string;
  generatedBy: string;
  finalizedAt?: string;
  finalizedBy?: string;
  fieldCount: number;
  orderCount: number;
  totalRequestedQuantity: number;
  totalApprovedQuantity: number;
  totalSuppliedQuantity: number;
  totalReceivedQuantity: number;
  totalNotReceivedQuantity: number;
  totalReturnedQuantity: number;
  totalOutstandingQuantity: number;
  totalOperationalCost: number | string;
  currency: string;
  sourceOrderIds: string[];
  sourceCostIds: string[];
  fieldSnapshots: AnnualAuditFieldSnapshot[];
  calculationNote: string;
}
