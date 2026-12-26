import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useScopedFieldSelection } from '../hooks/useScopedFieldSelection';
import { getApiErrorMessage } from '../utils/apiError';
import { AgricultureLoader } from '../components/common/AgricultureLoader';
import { annualAuditService } from '../services/annualAuditService';
import type { AnnualFarmAudit } from '../types/assetSupply';

export const AnnualFarmAuditPage: React.FC = () => {
  const { farmId: paramFarmId } = useParams<{ farmId?: string }>();
  const { userRole } = useAuth();
  const { activeFarm, fields, loadingFields } = useScopedFieldSelection();
  const isOwner = userRole === 'owner';
  const farmId = paramFarmId || activeFarm?.farmId || fields[0]?.farmId || '';

  const [audits, setAudits] = useState<AnnualFarmAudit[]>([]);
  const [selected, setSelected] = useState<AnnualFarmAudit | null>(null);
  const [year, setYear] = useState<number>(new Date().getFullYear());
  const [reason, setReason] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    if (loadingFields && !paramFarmId) return;
    if (!farmId) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const resp = await annualAuditService.listAudits(farmId);
      const list = resp.data || [];
      setAudits(list);
      if (list.length > 0 && !selected) {
        setSelected(list[0]);
      } else if (selected) {
        setSelected(list.find((a) => a.auditId === selected.auditId) || list[0] || null);
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load annual farm audit reports.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [farmId, loadingFields]);

  const handleGenerate = async () => {
    if (!farmId) return;
    setBusy(true);
    setError(null);
    try {
      const resp = await annualAuditService.generateDraft(farmId, year);
      if (resp.data) {
        setSelected(resp.data);
        await load();
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to generate draft audit.');
    } finally {
      setBusy(false);
    }
  };

  const handleAction = async (type: 'finalize' | 'reopen' | 'amend') => {
    if (!farmId || !selected) return;
    if ((type === 'reopen' || type === 'amend') && !reason.trim()) {
      setError('Please enter a reason before reopening or amending an audit report.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const resp =
        type === 'finalize'
          ? await annualAuditService.finalizeAudit(farmId, selected.auditId)
          : type === 'reopen'
            ? await annualAuditService.reopenAudit(farmId, selected.auditId, reason.trim())
            : await annualAuditService.amendAudit(farmId, selected.auditId, reason.trim());
      setReason('');
      if (resp.data) {
        setSelected(resp.data);
        await load();
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : `Failed to ${type} audit.`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-5 max-w-[1500px] mx-auto pb-12">
      <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-emerald-100 text-emerald-700 flex items-center justify-center">
            <span className="material-symbols-outlined text-[28px]">fact_check</span>
          </div>
          <div>
            <h1 className="text-xl sm:text-2xl font-bold text-on-surface">Annual Farm Audit Report</h1>
            <p className="text-xs text-on-surface-variant">{activeFarm?.name || farmId}</p>
          </div>
        </div>
        {isOwner && (
          <div className="flex items-center gap-2">
            <input type="number" min={2000} max={2100} value={year} onChange={(e) => setYear(Number(e.target.value) || new Date().getFullYear())} className="w-24 h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm font-bold" />
            <button type="button" disabled={busy} onClick={handleGenerate} className="h-10 px-4 rounded-xl bg-emerald-600 hover:bg-emerald-700 disabled:opacity-60 text-white text-xs font-bold inline-flex items-center gap-1.5">
              {busy ? <AgricultureLoader mode="compact" message="Generating report..." /> : 'Generate Draft'}
            </button>
          </div>
        )}
      </div>

      {error && <div className="p-4 rounded-2xl bg-error/10 border border-error/30 text-xs text-error font-semibold">{error}</div>}

      {loading ? (
        <AgricultureLoader mode="section" message="Loading annual audit snapshots..." submessage="Fetching farm and field-wise records" />
      ) : audits.length === 0 ? (
        <div className="p-12 text-center bg-surface-container-lowest rounded-3xl border border-outline-variant/30">
          <span className="material-symbols-outlined text-[40px] text-on-surface-variant mb-2">description</span>
          <p className="text-sm font-bold text-on-surface">No annual audit reports generated yet</p>
        </div>
      ) : (
        <>
          <div className="flex flex-wrap gap-2">
            {audits.map((a) => (
              <button
                key={a.auditId}
                type="button"
                onClick={() => setSelected(a)}
                className={`px-3.5 py-2 rounded-xl text-xs font-bold border ${
                  selected?.auditId === a.auditId
                    ? 'bg-[#07254d] text-white border-[#07254d]'
                    : 'bg-surface-container-lowest text-on-surface border-outline-variant/30'
                }`}
              >
                {a.reportingYear} • v{a.version} ({a.status})
              </button>
            ))}
          </div>

          {selected && (
            <div className="space-y-4">
              {/* Farm Overview KPIs */}
              <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
                <div className="rounded-3xl p-4 bg-blue-50 border border-blue-200">
                  <p className="text-[11px] font-semibold text-blue-800">Fields / Orders</p>
                  <p className="text-xl font-extrabold text-blue-950">{selected.fieldCount} / {selected.orderCount}</p>
                </div>
                <div className="rounded-3xl p-4 bg-amber-50 border border-amber-200">
                  <p className="text-[11px] font-semibold text-amber-800">Requested / Supplied</p>
                  <p className="text-xl font-extrabold text-amber-950">{selected.totalRequestedQuantity} / {selected.totalSuppliedQuantity}</p>
                </div>
                <div className="rounded-3xl p-4 bg-purple-50 border border-purple-200">
                  <p className="text-[11px] font-semibold text-purple-800">Received / Outstanding</p>
                  <p className="text-xl font-extrabold text-purple-950">{selected.totalReceivedQuantity} / {selected.totalOutstandingQuantity}</p>
                </div>
                <div className="rounded-3xl p-4 bg-emerald-50 border border-emerald-200">
                  <p className="text-[11px] font-semibold text-emerald-800">Total Operational Cost</p>
                  <p className="text-xl font-extrabold text-emerald-950">৳{Number(selected.totalOperationalCost).toLocaleString()}</p>
                </div>
              </div>

              <div className="bg-surface-container-lowest rounded-3xl p-5 border border-outline-variant/30 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h2 className="text-base font-bold">{selected.farmName} — {selected.reportingYear} Audit (v{selected.version})</h2>
                    <p className="text-xs text-on-surface-variant">{selected.reportingPeriodStart} to {selected.reportingPeriodEnd} ({selected.periodBasis}) • Status: <strong>{selected.status}</strong></p>
                  </div>
                </div>
                <p className="text-[11px] text-on-surface-variant italic">{selected.calculationNote}</p>

                {isOwner && (
                  <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-outline-variant/20">
                    <input value={reason} onChange={(e) => setReason(e.target.value)} placeholder="Reason (required for reopen/amend)" className="h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs flex-1 min-w-[200px]" />
                    {(selected.status === 'DRAFT' || selected.status === 'REOPENED') && (
                      <button type="button" disabled={busy} onClick={() => handleAction('finalize')} className="h-9 px-4 rounded-xl bg-emerald-600 text-white text-xs font-bold">Finalize Snapshot</button>
                    )}
                    {selected.status === 'FINALIZED' && (
                      <button type="button" disabled={busy} onClick={() => handleAction('reopen')} className="h-9 px-4 rounded-xl bg-amber-600 text-white text-xs font-bold">Reopen</button>
                    )}
                    <button type="button" disabled={busy} onClick={() => handleAction('amend')} className="h-9 px-4 rounded-xl bg-blue-600 text-white text-xs font-bold">Create Amendment (New Version)</button>
                  </div>
                )}
              </div>

              {/* Field-wise Snapshots */}
              <div className="bg-surface-container-lowest rounded-3xl p-5 border border-outline-variant/30 overflow-x-auto">
                <h3 className="text-sm font-bold mb-3">Field-wise Asset & Cost Breakdown</h3>
                <table className="w-full text-left text-xs">
                  <thead>
                    <tr className="border-b border-outline-variant/30 text-on-surface-variant">
                      <th className="py-2 pr-3">Field</th>
                      <th className="py-2 pr-3">Orders</th>
                      <th className="py-2 pr-3">Req</th>
                      <th className="py-2 pr-3">Supplied</th>
                      <th className="py-2 pr-3">Received</th>
                      <th className="py-2 pr-3">Returned</th>
                      <th className="py-2 pr-3">Outstanding</th>
                      <th className="py-2">Operational Cost</th>
                    </tr>
                  </thead>
                  <tbody>
                    {selected.fieldSnapshots.map((s) => (
                      <tr key={s.fieldId} className="border-b border-outline-variant/20">
                        <td className="py-2.5 pr-3 font-bold">{s.fieldName}</td>
                        <td className="py-2.5 pr-3">{s.orderCount}</td>
                        <td className="py-2.5 pr-3">{s.requestedQuantity}</td>
                        <td className="py-2.5 pr-3">{s.suppliedQuantity}</td>
                        <td className="py-2.5 pr-3 text-emerald-700 font-semibold">{s.receivedQuantity}</td>
                        <td className="py-2.5 pr-3 text-rose-700">{s.returnedQuantity}</td>
                        <td className="py-2.5 pr-3 font-semibold">{s.outstandingQuantity}</td>
                        <td className="py-2.5 font-extrabold text-emerald-800">৳{Number(s.totalCost).toLocaleString()}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
};
