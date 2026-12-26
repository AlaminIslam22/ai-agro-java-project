import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useScopedFieldSelection } from '../hooks/useScopedFieldSelection';
import { getApiErrorMessage } from '../utils/apiError';
import { AgricultureLoader } from '../components/common/AgricultureLoader';
import { fieldCostService } from '../services/fieldCostService';
import type { FieldCost, FieldCostSummary } from '../types/assetSupply';

const COST_CATEGORIES = [
  'Seeds', 'Fertilizers', 'Pesticides', 'Labor', 'Irrigation',
  'Machinery', 'Transportation', 'Land Preparation', 'Maintenance', 'Other',
];

export const FieldCostsPage: React.FC = () => {
  const { fieldId: routeFieldId } = useParams<{ fieldId: string }>();
  const { userRole } = useAuth();
  const { activeFarm, selectedField, loadingFields, fieldsError } = useScopedFieldSelection();
  const isOwner = userRole === 'owner';
  const prefix = isOwner ? '/dashboard' : '/farmer';
  const fieldId = selectedField?.fieldId || (routeFieldId ? decodeURIComponent(routeFieldId) : '');
  const resolvedFarmId = selectedField?.farmId || activeFarm?.farmId || '';
  const farmLabel = activeFarm?.name || resolvedFarmId || 'Farm';

  const [costs, setCosts] = useState<FieldCost[]>([]);
  const [summary, setSummary] = useState<FieldCostSummary | null>(null);
  const [categoryFilter, setCategoryFilter] = useState('');
  const [yearFilter, setYearFilter] = useState<number>(new Date().getFullYear());
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [editingId, setEditingId] = useState<string | null>(null);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState('Seeds');
  const [amount, setAmount] = useState('');
  const [costDate, setCostDate] = useState(new Date().toISOString().slice(0, 10));
  const [description, setDescription] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [saving, setSaving] = useState(false);

  const load = async () => {
    if (loadingFields) return;
    if (!resolvedFarmId || !fieldId) {
      setLoading(false);
      if (fieldsError) setError(fieldsError);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const [listResp, sumResp] = await Promise.all([
        fieldCostService.listCosts(resolvedFarmId, fieldId, {
          category: categoryFilter || undefined,
          year: yearFilter,
          q: search.trim() || undefined,
        }),
        fieldCostService.getSummary(resolvedFarmId, fieldId, yearFilter),
      ]);
      setCosts(listResp.data || []);
      setSummary(sumResp.data || null);
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load field costs.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resolvedFarmId, fieldId, categoryFilter, yearFilter, loadingFields]);

  const resetForm = () => {
    setEditingId(null);
    setTitle('');
    setCategory('Seeds');
    setAmount('');
    setCostDate(new Date().toISOString().slice(0, 10));
    setDescription('');
    setShowForm(false);
  };

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    if (saving) return;
    if (!resolvedFarmId || !fieldId) {
      setError('Unable to resolve farm context for this field.');
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const payload = { title, category, amount, currency: 'BDT', costDate, description };
      if (editingId) {
        await fieldCostService.updateCost(resolvedFarmId, fieldId, editingId, payload);
      } else {
        await fieldCostService.createCost(resolvedFarmId, fieldId, payload);
      }
      resetForm();
      await load();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to save cost record.'));
    } finally {
      setSaving(false);
    }
  };

  const handleEdit = (c: FieldCost) => {
    setEditingId(c.costId);
    setTitle(c.title);
    setCategory(c.category);
    setAmount(String(c.amount));
    setCostDate(c.costDate);
    setDescription(c.description || '');
    setShowForm(true);
  };

  const handleDelete = async (costId: string) => {
    if (!resolvedFarmId || !fieldId) return;
    if (!window.confirm('Soft-delete this cost record? Its history will remain preserved for audit.')) return;
    try {
      await fieldCostService.deleteCost(resolvedFarmId, fieldId, costId, 'Removed from Field Costs page');
      await load();
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to delete cost.'));
    }
  };

  const totalNum = Number(summary?.totalCost || 0);
  const categoryEntries = Object.entries(summary?.categoryTotals || {});

  return (
    <div className="space-y-5 max-w-[1500px] mx-auto pb-12">
      <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 shadow-sm border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-emerald-100 text-emerald-700 flex items-center justify-center">
            <span className="material-symbols-outlined text-[28px]">payments</span>
          </div>
          <div>
            <div className="text-xs text-on-surface-variant">
              <Link to={`${prefix}/fields/${encodeURIComponent(fieldId || '')}/overview`} className="text-primary font-semibold hover:underline">
                Field Dashboard
              </Link>{' '}
              / Field Costs
            </div>
            <h1 className="text-xl sm:text-2xl font-bold text-on-surface">Field Costs & Summary</h1>
            <p className="text-xs text-on-surface-variant">{farmLabel} • Field: <span className="font-semibold">{selectedField?.name || fieldId}</span></p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => {
            resetForm();
            setShowForm(true);
          }}
          className="h-10 px-4 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-bold inline-flex items-center gap-1.5"
        >
          <span className="material-symbols-outlined text-[18px]">add</span>
          <span>Add Cost</span>
        </button>
      </div>

      {/* KPI Pastel Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className="rounded-3xl p-5 bg-emerald-50 border border-emerald-200">
          <p className="text-xs font-semibold text-emerald-800">Total Field Cost ({yearFilter})</p>
          <p className="text-2xl font-extrabold text-emerald-950 mt-1">৳{Number(summary?.totalCost || 0).toLocaleString()}</p>
        </div>
        <div className="rounded-3xl p-5 bg-blue-50 border border-blue-200">
          <p className="text-xs font-semibold text-blue-800">Current Month Cost</p>
          <p className="text-2xl font-extrabold text-blue-950 mt-1">৳{Number(summary?.currentMonthCost || 0).toLocaleString()}</p>
        </div>
        <div className="rounded-3xl p-5 bg-purple-50 border border-purple-200">
          <p className="text-xs font-semibold text-purple-800">Recorded Entries</p>
          <p className="text-2xl font-extrabold text-purple-950 mt-1">{summary?.costCount ?? 0}</p>
        </div>
      </div>

      {error && <div className="p-4 rounded-2xl bg-error/10 border border-error/30 text-xs text-error font-semibold">{error}</div>}

      {showForm && (
        <form onSubmit={handleSave} className="bg-surface-container-lowest rounded-3xl p-5 border border-emerald-300 space-y-4">
          <h2 className="text-base font-bold text-on-surface">{editingId ? 'Edit Cost Entry' : 'Add Field Cost'}</h2>
          <div className="grid grid-cols-1 md:grid-cols-4 gap-3">
            <input required value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Title (e.g., Urea Fertilizer)" className="h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm" />
            <select value={category} onChange={(e) => setCategory(e.target.value)} className="h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm">
              {COST_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
            <input required type="number" step="0.01" min="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} placeholder="Amount (৳)" className="h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm" />
            <input required type="date" value={costDate} onChange={(e) => setCostDate(e.target.value)} className="h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm" />
          </div>
          <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Description (optional)" className="w-full h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm" />
          <div className="flex justify-end gap-2">
            <button type="button" disabled={saving} onClick={resetForm} className="h-9 px-4 rounded-xl bg-surface-container text-xs font-bold disabled:opacity-50">Cancel</button>
            <button type="submit" disabled={saving} className="h-9 px-5 rounded-xl bg-emerald-600 text-white text-xs font-bold inline-flex items-center gap-1.5 disabled:opacity-60">
              {saving ? <AgricultureLoader mode="compact" message="Saving cost..." /> : 'Save Cost'}
            </button>
          </div>
        </form>
      )}

      {/* Category Summary Bars */}
      {categoryEntries.length > 0 && (
        <div className="bg-surface-container-lowest rounded-3xl p-5 border border-outline-variant/30 space-y-3">
          <h2 className="text-sm font-bold text-on-surface">Category-wise Summary ({yearFilter})</h2>
          <div className="space-y-2">
            {categoryEntries.map(([cat, val]) => {
              const amt = Number(val);
              const pct = totalNum > 0 ? Math.min(100, Math.round((amt / totalNum) * 100)) : 0;
              return (
                <div key={cat} className="space-y-1">
                  <div className="flex justify-between text-xs font-semibold">
                    <span>{cat}</span>
                    <span>৳{amt.toLocaleString()} ({pct}%)</span>
                  </div>
                  <div className="h-2.5 rounded-full bg-surface-container-low overflow-hidden">
                    <div className="h-full bg-emerald-500 rounded-full" style={{ width: `${pct}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        </div>
      )}

      {/* Filters & History */}
      <div className="bg-surface-container-lowest rounded-3xl p-5 border border-outline-variant/30 space-y-4">
        <div className="flex flex-wrap gap-3 items-center">
          <input value={search} onChange={(e) => setSearch(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && load()} placeholder="Search cost entries..." className="h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs" />
          <select value={categoryFilter} onChange={(e) => setCategoryFilter(e.target.value)} className="h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs">
            <option value="">All Categories</option>
            {COST_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
          </select>
          <input type="number" value={yearFilter} onChange={(e) => setYearFilter(Number(e.target.value) || new Date().getFullYear())} className="w-24 h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs font-bold" />
        </div>

        {loading ? (
          <AgricultureLoader mode="section" message="Loading field costs..." submessage="Calculating category and monthly totals" />
        ) : costs.length === 0 ? (
          <p className="text-xs text-on-surface-variant py-8 text-center">No cost records found for this filter.</p>
        ) : (
          <div className="space-y-2">
            {costs.map((c) => (
              <div key={c.costId} className="p-3.5 rounded-2xl bg-surface-container-low/70 border border-outline-variant/20 flex flex-wrap items-center justify-between gap-3">
                <div>
                  <p className="text-sm font-bold text-on-surface">{c.title}</p>
                  <p className="text-[11px] text-on-surface-variant">{c.category} • {c.costDate} {c.description ? `• ${c.description}` : ''}</p>
                </div>
                <div className="flex items-center gap-3">
                  <span className="text-sm font-extrabold text-emerald-800">৳{Number(c.amount).toLocaleString()}</span>
                  <button type="button" onClick={() => handleEdit(c)} className="text-xs font-bold text-blue-600 hover:underline">Edit</button>
                  <button type="button" onClick={() => handleDelete(c.costId)} className="text-xs font-bold text-error hover:underline">Delete</button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
