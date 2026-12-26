import React, { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useScopedFieldSelection } from '../hooks/useScopedFieldSelection';
import { getApiErrorMessage } from '../utils/apiError';
import { AgricultureLoader } from '../components/common/AgricultureLoader';
import { assetService } from '../services/assetService';
import type {
  AssetCatalogItem,
  AssetCategory,
  AssetOrderPriority,
} from '../types/assetSupply';

interface SelectedDraftItem {
  item: AssetCatalogItem;
  quantity: number;
  unit: string;
  description: string;
}

const CATEGORY_TINTS = [
  'bg-blue-50 text-blue-700 border-blue-200',
  'bg-emerald-50 text-emerald-700 border-emerald-200',
  'bg-cyan-50 text-cyan-700 border-cyan-200',
  'bg-purple-50 text-purple-700 border-purple-200',
  'bg-lime-50 text-lime-700 border-lime-200',
  'bg-amber-50 text-amber-700 border-amber-200',
  'bg-indigo-50 text-indigo-700 border-indigo-200',
  'bg-orange-50 text-orange-700 border-orange-200',
  'bg-rose-50 text-rose-700 border-rose-200',
];

export const AssetSupplyCatalogPage: React.FC = () => {
  const { fieldId: routeFieldId } = useParams<{ fieldId: string }>();
  const { userRole } = useAuth();
  const { activeFarm, selectedField, loadingFields, fieldsError } = useScopedFieldSelection();
  const navigate = useNavigate();
  const isOwner = userRole === 'owner';
  const prefix = isOwner ? '/dashboard' : '/farmer';
  const fieldId = selectedField?.fieldId || (routeFieldId ? decodeURIComponent(routeFieldId) : '');
  const resolvedFarmId = selectedField?.farmId || activeFarm?.farmId || '';
  const farmLabel = activeFarm?.name || resolvedFarmId || 'Farm';
  const idempotencyKeyRef = useRef<string | null>(null);

  const [categories, setCategories] = useState<AssetCategory[]>([]);
  const [catalog, setCatalog] = useState<AssetCatalogItem[]>([]);
  const [activeCategory, setActiveCategory] = useState<string>('');
  const [query, setQuery] = useState('');
  const [selected, setSelected] = useState<Record<string, SelectedDraftItem>>({});
  const [step, setStep] = useState<'catalog' | 'summary'>('catalog');
  const [priority, setPriority] = useState<AssetOrderPriority>('NORMAL');
  const [requiredDate, setRequiredDate] = useState('');
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successOrderId, setSuccessOrderId] = useState<string | null>(null);

  useEffect(() => {
    let mounted = true;
    async function load() {
      setLoading(true);
      setError(null);
      try {
        const [catResp, itemResp] = await Promise.all([
          assetService.getCategories(),
          assetService.searchCatalog(),
        ]);
        if (mounted) {
          setCategories(catResp.data || []);
          setCatalog(itemResp.data || []);
        }
      } catch (err) {
        if (mounted) setError(err instanceof Error ? err.message : 'Failed to load asset catalog.');
      } finally {
        if (mounted) setLoading(false);
      }
    }
    load();
    return () => {
      mounted = false;
    };
  }, []);

  const filteredItems = useMemo(() => {
    const q = query.trim().toLowerCase();
    return catalog.filter((item) => {
      if (activeCategory && item.categoryId !== activeCategory) return false;
      if (!q) return true;
      return (
        item.name.toLowerCase().includes(q) ||
        item.categoryName.toLowerCase().includes(q) ||
        (item.description && item.description.toLowerCase().includes(q))
      );
    });
  }, [catalog, activeCategory, query]);

  const selectedList = Object.values(selected);
  const categoryTintMap = useMemo(() => {
    const map: Record<string, string> = {};
    categories.forEach((c, i) => {
      map[c.categoryId] = CATEGORY_TINTS[i % CATEGORY_TINTS.length];
    });
    return map;
  }, [categories]);

  const toggleSelect = (item: AssetCatalogItem) => {
    idempotencyKeyRef.current = null;
    setSelected((prev) => {
      if (prev[item.assetId]) {
        const next = { ...prev };
        delete next[item.assetId];
        return next;
      }
      return {
        ...prev,
        [item.assetId]: { item, quantity: 1, unit: item.defaultUnit || 'unit', description: '' },
      };
    });
  };

  const updateDraft = (assetId: string, patch: Partial<SelectedDraftItem>) => {
    idempotencyKeyRef.current = null;
    setSelected((prev) => ({
      ...prev,
      [assetId]: { ...prev[assetId], ...patch },
    }));
  };

  const handleSubmit = async () => {
    if (submitting) return;
    if (loadingFields) {
      setError('Loading your field assignment details. Please wait a moment and try again.');
      return;
    }
    if (!fieldId || !resolvedFarmId) {
      setError(
        fieldsError ||
          'Unable to resolve the farm for this field. Please confirm you are actively assigned to this field and try again.'
      );
      return;
    }
    if (selectedList.length === 0) {
      setError('Please select at least one asset before submitting.');
      return;
    }
    for (const entry of selectedList) {
      const qty = Number(entry.quantity);
      if (!Number.isFinite(qty) || qty <= 0) {
        setError(`Quantity must be greater than zero for ${entry.item.name}.`);
        return;
      }
      if (!entry.unit || !entry.unit.trim()) {
        setError(`Please select a valid unit for ${entry.item.name}.`);
        return;
      }
    }

    setSubmitting(true);
    setError(null);
    setSuccessOrderId(null);
    try {
      if (!idempotencyKeyRef.current) {
        idempotencyKeyRef.current = `req-${fieldId}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
      }
      const resp = await assetService.createOrder(resolvedFarmId, fieldId, {
        items: selectedList.map((s) => ({
          assetId: s.item.assetId,
          quantity: Number(s.quantity),
          unit: s.unit.trim(),
          description: s.description.trim() || undefined,
        })),
        priority,
        requiredDate: requiredDate || undefined,
        idempotencyKey: idempotencyKeyRef.current,
      });
      if (!resp?.success || !resp.data?.orderId) {
        throw new Error(resp?.message || 'The server did not confirm order creation.');
      }
      idempotencyKeyRef.current = null;
      setSuccessOrderId(resp.data.orderId);
      setSelected({});
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to submit asset request.'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="space-y-5 max-w-[1500px] mx-auto pb-20">
      {/* Header Banner */}
      <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 shadow-sm border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-blue-100 text-blue-700 flex items-center justify-center">
            <span className="material-symbols-outlined text-[28px]">inventory_2</span>
          </div>
          <div>
            <div className="flex items-center gap-2 text-xs text-on-surface-variant">
              <Link to={`${prefix}/fields/${encodeURIComponent(fieldId || '')}/overview`} className="text-primary font-semibold hover:underline">
                Field Dashboard
              </Link>
              <span>/</span>
              <span>Asset Supply</span>
            </div>
            <h1 className="text-xl sm:text-2xl font-bold text-on-surface">
              {step === 'catalog' ? 'Asset Supply Catalog' : 'Review & Submit Asset Request'}
            </h1>
            <p className="text-xs text-on-surface-variant">
              {farmLabel} • Field: <span className="font-semibold">{selectedField?.name || fieldId}</span>
            </p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <Link
            to={`${prefix}/fields/${encodeURIComponent(fieldId || '')}/asset-orders`}
            className="h-10 px-4 rounded-xl bg-surface-container-low hover:bg-surface-container text-on-surface text-xs font-bold inline-flex items-center gap-1.5 border border-outline-variant/30 no-underline"
          >
            <span className="material-symbols-outlined text-[18px]">local_shipping</span>
            <span>Asset Orders</span>
          </Link>
          {step === 'catalog' && selectedList.length > 0 && (
            <button
              type="button"
              onClick={() => setStep('summary')}
              className="h-10 px-5 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold inline-flex items-center gap-1.5 shadow-sm"
            >
              <span>Continue ({selectedList.length})</span>
              <span className="material-symbols-outlined text-[18px]">arrow_forward</span>
            </button>
          )}
        </div>
      </div>

      {error && (
        <div className="p-4 rounded-2xl bg-error/10 border border-error/30 text-sm text-error font-medium">{error}</div>
      )}

      {successOrderId && (
        <div className="p-5 rounded-3xl bg-emerald-50 border border-emerald-200 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <span className="material-symbols-outlined text-[30px] text-emerald-600">check_circle</span>
            <div>
              <h2 className="text-base font-bold text-emerald-900">Asset Request Submitted</h2>
              <p className="text-xs text-emerald-800">Order ID: <span className="font-mono font-bold">{successOrderId}</span></p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate(`${prefix}/fields/${encodeURIComponent(fieldId || '')}/asset-orders`)}
            className="h-9 px-4 rounded-xl bg-emerald-600 text-white text-xs font-bold hover:bg-emerald-700"
          >
            View Field Orders
          </button>
        </div>
      )}

      {step === 'catalog' ? (
        <>
          {/* Search & 9-Category Pills */}
          <div className="bg-surface-container-lowest rounded-3xl p-4 sm:p-5 border border-outline-variant/30 space-y-4">
            <div className="relative max-w-md">
              <span className="material-symbols-outlined text-[20px] text-on-surface-variant absolute left-3.5 top-1/2 -translate-y-1/2">search</span>
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                placeholder="Search tractors, sensors, seeds, fertilizers..."
                className="w-full h-11 pl-11 pr-4 rounded-2xl bg-surface-container-low border border-outline-variant/30 text-sm focus:outline-none focus:ring-2 focus:ring-blue-500/40"
              />
            </div>

            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setActiveCategory('')}
                className={`px-3.5 py-2 rounded-full text-xs font-bold border transition-colors ${
                  activeCategory === ''
                    ? 'bg-blue-600 text-white border-blue-600'
                    : 'bg-surface-container-low text-on-surface border-outline-variant/30 hover:bg-surface-container'
                }`}
              >
                All ({catalog.length})
              </button>
              {categories.map((cat) => (
                <button
                  key={cat.categoryId}
                  type="button"
                  onClick={() => setActiveCategory(cat.categoryId)}
                  className={`px-3.5 py-2 rounded-full text-xs font-bold border inline-flex items-center gap-1.5 transition-colors ${
                    activeCategory === cat.categoryId
                      ? 'bg-blue-600 text-white border-blue-600'
                      : 'bg-surface-container-low text-on-surface border-outline-variant/30 hover:bg-surface-container'
                  }`}
                >
                  <span className="material-symbols-outlined text-[15px]">{cat.icon}</span>
                  <span>{cat.name}</span>
                </button>
              ))}
            </div>
          </div>

          {loading ? (
            <AgricultureLoader mode="section" message="Loading agricultural asset catalog..." submessage="Preparing all 9 asset categories" />
          ) : filteredItems.length === 0 ? (
            <div className="p-12 text-center bg-surface-container-lowest rounded-3xl border border-outline-variant/30">
              <span className="material-symbols-outlined text-[40px] text-on-surface-variant mb-2">search_off</span>
              <p className="text-sm font-semibold text-on-surface">No matching assets found</p>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4 gap-4">
              {filteredItems.map((item) => {
                const isSelected = Boolean(selected[item.assetId]);
                const tint = categoryTintMap[item.categoryId] || CATEGORY_TINTS[0];
                return (
                  <button
                    key={item.assetId}
                    type="button"
                    onClick={() => toggleSelect(item)}
                    className={`text-left rounded-3xl p-4 border-2 transition-all flex flex-col justify-between gap-3 ${
                      isSelected
                        ? 'bg-blue-50/80 border-blue-600 shadow-md'
                        : 'bg-surface-container-lowest border-outline-variant/30 hover:border-blue-300 hover:shadow-sm'
                    }`}
                  >
                    <div className="flex items-start justify-between gap-2 w-full">
                      <div className={`w-12 h-12 rounded-2xl border flex items-center justify-center shrink-0 ${tint}`}>
                        <span className="material-symbols-outlined text-[26px]">{item.icon}</span>
                      </div>
                      <span
                        className={`w-7 h-7 rounded-full flex items-center justify-center border ${
                          isSelected
                            ? 'bg-blue-600 border-blue-600 text-white'
                            : 'bg-surface-container-low border-outline-variant/40 text-transparent'
                        }`}
                      >
                        <span className="material-symbols-outlined text-[16px]">check</span>
                      </span>
                    </div>
                    <div className="space-y-1">
                      <h3 className="text-sm font-bold text-on-surface leading-snug">{item.name}</h3>
                      <p className="text-[11px] text-on-surface-variant line-clamp-2">{item.description}</p>
                    </div>
                    <div className="flex items-center justify-between text-[11px] font-semibold text-on-surface-variant pt-1 border-t border-outline-variant/20">
                      <span className="truncate">{item.categoryName}</span>
                      <span className="uppercase">{item.defaultUnit}</span>
                    </div>
                  </button>
                );
              })}
            </div>
          )}

          {/* Sticky Selection Bar */}
          {selectedList.length > 0 && (
            <div className="fixed bottom-4 left-1/2 -translate-x-1/2 z-30 bg-[#07254d] text-white px-5 py-3 rounded-2xl shadow-xl flex items-center gap-4">
              <span className="text-sm font-bold">{selectedList.length} asset(s) selected</span>
              <button
                type="button"
                onClick={() => setStep('summary')}
                className="h-9 px-4 rounded-xl bg-blue-500 hover:bg-blue-400 text-white text-xs font-bold inline-flex items-center gap-1"
              >
                <span>Continue</span>
                <span className="material-symbols-outlined text-[16px]">arrow_forward</span>
              </button>
            </div>
          )}
        </>
      ) : (
        /* Request Summary Step */
        <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 border border-outline-variant/30 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <button
              type="button"
              onClick={() => setStep('catalog')}
              className="text-xs font-bold text-primary inline-flex items-center gap-1 hover:underline"
            >
              <span className="material-symbols-outlined text-[16px]">arrow_back</span>
              <span>Back to Catalog</span>
            </button>
            <span className="text-xs font-semibold text-on-surface-variant">
              Submission Date: {new Date().toISOString().slice(0, 10)}
            </span>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <label className="block space-y-1 text-xs font-bold text-on-surface">
              <span>Priority</span>
              <select
                value={priority}
                onChange={(e) => setPriority(e.target.value as AssetOrderPriority)}
                className="w-full h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm"
              >
                <option value="NORMAL">NORMAL</option>
                <option value="URGENT">URGENT</option>
              </select>
            </label>
            <label className="block space-y-1 text-xs font-bold text-on-surface">
              <span>Required Date (Optional)</span>
              <input
                type="date"
                value={requiredDate}
                onChange={(e) => setRequiredDate(e.target.value)}
                className="w-full h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-sm"
              />
            </label>
          </div>

          <div className="space-y-3">
            {selectedList.map(({ item, quantity, unit, description }) => (
              <div key={item.assetId} className="p-4 rounded-2xl bg-surface-container-low/60 border border-outline-variant/30 grid grid-cols-1 md:grid-cols-12 gap-3 items-center">
                <div className="md:col-span-4 flex items-center gap-3">
                  <div className="w-10 h-10 rounded-xl bg-blue-100 text-blue-700 flex items-center justify-center shrink-0">
                    <span className="material-symbols-outlined text-[22px]">{item.icon}</span>
                  </div>
                  <div>
                    <p className="text-sm font-bold text-on-surface">{item.name}</p>
                    <p className="text-[11px] text-on-surface-variant">{item.categoryName}</p>
                  </div>
                </div>
                <div className="md:col-span-2">
                  <input
                    type="number"
                    min={0.1}
                    step="any"
                    value={quantity}
                    onChange={(e) => updateDraft(item.assetId, { quantity: Number(e.target.value) })}
                    className="w-full h-9 px-3 rounded-xl bg-white border border-outline-variant/40 text-sm font-semibold"
                    aria-label={`${item.name} quantity`}
                  />
                </div>
                <div className="md:col-span-2">
                  <select
                    value={unit}
                    onChange={(e) => updateDraft(item.assetId, { unit: e.target.value })}
                    className="w-full h-9 px-2 rounded-xl bg-white border border-outline-variant/40 text-sm"
                  >
                    {(item.allowedUnits?.length ? item.allowedUnits : [item.defaultUnit]).map((u) => (
                      <option key={u} value={u}>{u}</option>
                    ))}
                  </select>
                </div>
                <div className="md:col-span-3">
                  <input
                    type="text"
                    value={description}
                    onChange={(e) => updateDraft(item.assetId, { description: e.target.value })}
                    placeholder="Note (optional)"
                    className="w-full h-9 px-3 rounded-xl bg-white border border-outline-variant/40 text-xs"
                  />
                </div>
                <div className="md:col-span-1 flex justify-end">
                  <button
                    type="button"
                    onClick={() => toggleSelect(item)}
                    className="text-error hover:bg-error/10 p-1.5 rounded-lg"
                    title="Remove item"
                  >
                    <span className="material-symbols-outlined text-[18px]">delete</span>
                  </button>
                </div>
              </div>
            ))}
          </div>

          <div className="flex justify-end pt-3 border-t border-outline-variant/20">
              <button
                type="button"
                disabled={submitting || selectedList.length === 0}
                onClick={handleSubmit}
                className="h-11 px-6 rounded-2xl bg-blue-600 hover:bg-blue-700 disabled:opacity-50 text-white text-sm font-bold inline-flex items-center gap-2 shadow-sm"
              >
                {submitting ? (
                  <AgricultureLoader mode="compact" message="Submitting asset request..." />
                ) : (
                  <>
                    <span className="material-symbols-outlined text-[20px]">send</span>
                    <span>Submit Asset Request</span>
                  </>
                )}
              </button>
          </div>
        </div>
      )}
    </div>
  );
};
