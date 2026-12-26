import { describe, it, expect } from 'vitest';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

function readPage(name: string): string {
  return readFileSync(resolve(__dirname, name), 'utf8').replace(/\r\n/g, '\n');
}

describe('Farmer Asset Supply / Orders / Costs / Audit farm context resolution', () => {
  it('AssetSupplyCatalogPage resolves farmId from useScopedFieldSelection instead of activeFarm-only guard', () => {
    const src = readPage('AssetSupplyCatalogPage.tsx');
    expect(src).toContain('useScopedFieldSelection');
    expect(src).toContain('const resolvedFarmId = selectedField?.farmId || activeFarm?.farmId || \'\';');
    expect(src).not.toContain('if (!activeFarm?.farmId || !fieldId || selectedList.length === 0) return;');
    expect(src).toContain('idempotencyKeyRef');
    expect(src).toContain('getApiErrorMessage');
    expect(src).toContain('!resp?.success || !resp.data?.orderId');
  });

  it('AssetOrdersPage, FieldCostsPage, and AnnualFarmAuditPage resolve farmId for assigned farmers', () => {
    for (const file of ['AssetOrdersPage.tsx', 'FieldCostsPage.tsx', 'AnnualFarmAuditPage.tsx']) {
      const src = readPage(file);
      expect(src).toContain('useScopedFieldSelection');
      expect(src).toContain('getApiErrorMessage');
    }
  });

  it('FieldDashboardOverviewPage and FieldDetailsPage gate FieldDemoTelemetryPanel strictly on AUTOMATIC_IOT fields', () => {
    const overviewSrc = readPage('FieldDashboardOverviewPage.tsx');
    const detailsSrc = readPage('FieldDetailsPage.tsx');
    expect(overviewSrc).toContain("selectedField.rawField?.source === 'AUTOMATIC_IOT'");
    expect(detailsSrc).toContain("field.source === 'AUTOMATIC_IOT'");
  });

  it('FieldHistoryDashboard enforces client-side fieldId scoping on upload history items', () => {
    const histSrc = readPage('../components/monitoring/FieldHistoryDashboard.tsx');
    expect(histSrc).toContain('item.fieldId === fieldId');
  });

  it('AssetOrdersPage computes remainingToConfirm and caps confirmation quantity input', () => {
    const ordersSrc = readPage('AssetOrdersPage.tsx');
    expect(ordersSrc).toContain('getRemainingToConfirm');
    expect(ordersSrc).toContain('remainingToConfirm > 0');
    expect(ordersSrc).toContain('max={remainingToConfirm}');
    expect(ordersSrc).toContain('All {item.suppliedQuantity} {item.unit} confirmed');
  });
});
