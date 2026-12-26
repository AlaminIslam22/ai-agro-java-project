import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useScopedFieldSelection } from '../hooks/useScopedFieldSelection';
import { getApiErrorMessage } from '../utils/apiError';
import { AgricultureLoader } from '../components/common/AgricultureLoader';
import { assetService } from '../services/assetService';
import type {
  AssetConfirmationStatus,
  AssetOrder,
  AssetOrderStatus,
} from '../types/assetSupply';

const STATUS_BADGE: Record<AssetOrderStatus, string> = {
  PENDING: 'bg-amber-100 text-amber-800 border-amber-200',
  APPROVED: 'bg-blue-100 text-blue-800 border-blue-200',
  PROCESSING: 'bg-purple-100 text-purple-800 border-purple-200',
  PARTIALLY_SENT: 'bg-orange-100 text-orange-800 border-orange-200',
  SENT: 'bg-emerald-100 text-emerald-800 border-emerald-200',
  CANCELLED: 'bg-slate-100 text-slate-700 border-slate-200',
  REJECTED: 'bg-rose-100 text-rose-800 border-rose-200',
};

const FILTER_TABS: Array<{ label: string; value: AssetOrderStatus | '' }> = [
  { label: 'All', value: '' },
  { label: 'Pending', value: 'PENDING' },
  { label: 'Approved', value: 'APPROVED' },
  { label: 'Processing', value: 'PROCESSING' },
  { label: 'Partial', value: 'PARTIALLY_SENT' },
  { label: 'Sent', value: 'SENT' },
  { label: 'Cancelled', value: 'CANCELLED' },
  { label: 'Rejected', value: 'REJECTED' },
];

export const AssetOrdersPage: React.FC = () => {
  const { fieldId: routeFieldId } = useParams<{ fieldId: string }>();
  const { userRole } = useAuth();
  const { activeFarm, selectedField, loadingFields, fieldsError } = useScopedFieldSelection();
  const isOwner = userRole === 'owner';
  const prefix = isOwner ? '/dashboard' : '/farmer';
  const fieldId = selectedField?.fieldId || (routeFieldId ? decodeURIComponent(routeFieldId) : '');
  const resolvedFarmId = selectedField?.farmId || activeFarm?.farmId || '';
  const farmLabel = activeFarm?.name || resolvedFarmId || 'Farm';

  const [orders, setOrders] = useState<AssetOrder[]>([]);
  const [statusFilter, setStatusFilter] = useState<AssetOrderStatus | ''>('');
  const [selectedOrder, setSelectedOrder] = useState<AssetOrder | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [confirmNote, setConfirmNote] = useState('');
  const [confirmQtyMap, setConfirmQtyMap] = useState<Record<string, number>>({});
  const [confirmBusy, setConfirmBusy] = useState(false);

  const getRemainingToConfirm = (item: AssetOrder['items'][number]) => {
    const confirmed = item.receivedQuantity + item.notReceivedQuantity + item.returnedQuantity;
    return Math.max(0, Number((item.suppliedQuantity - confirmed).toFixed(4)));
  };

  const loadOrders = async () => {
    if (loadingFields) return;
    if (!resolvedFarmId || !fieldId) {
      setLoading(false);
      if (fieldsError) setError(fieldsError);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const resp = await assetService.listFieldOrders(resolvedFarmId, fieldId, statusFilter);
      const list = resp.data || [];
      setOrders(list);
      if (selectedOrder) {
        const refreshed = list.find((o) => o.orderId === selectedOrder.orderId) || null;
        setSelectedOrder(refreshed);
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to load asset orders.'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadOrders();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [resolvedFarmId, fieldId, statusFilter, loadingFields]);

  const handleConfirm = async (order: AssetOrder, itemId: string, status: AssetConfirmationStatus, maxRemaining: number) => {
    if (!resolvedFarmId || !fieldId) {
      setError('Unable to resolve farm context for this field.');
      return;
    }
    const qty = confirmQtyMap[itemId] ?? maxRemaining;
    if (!Number.isFinite(qty) || qty <= 0) {
      setError('Confirmation quantity must be greater than zero.');
      return;
    }
    if (qty > maxRemaining + 1e-6) {
      setError(`Confirmation quantity (${qty}) exceeds remaining unconfirmed supplied quantity (${maxRemaining}).`);
      return;
    }
    if ((status === 'NOT_RECEIVED' || status === 'RETURNED') && !confirmNote.trim()) {
      setError('Please enter a short explanatory note before marking NOT_RECEIVED or RETURNED.');
      return;
    }
    setConfirmBusy(true);
    setError(null);
    try {
      const resp = await assetService.confirmReceipt(resolvedFarmId, fieldId, order.orderId, {
        assetItemId: itemId,
        status,
        quantity: qty,
        note: confirmNote.trim() || undefined,
      });
      setConfirmNote('');
      setConfirmQtyMap((prev) => {
        const next = { ...prev };
        delete next[itemId];
        return next;
      });
      if (resp.data) {
        setSelectedOrder(resp.data);
        setOrders((prev) => prev.map((o) => (o.orderId === resp.data!.orderId ? resp.data! : o)));
      }
    } catch (err) {
      setError(getApiErrorMessage(err, 'Failed to confirm item receipt.'));
    } finally {
      setConfirmBusy(false);
    }
  };

  return (
    <div className="space-y-5 max-w-[1500px] mx-auto pb-12">
      <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 shadow-sm border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-indigo-100 text-indigo-700 flex items-center justify-center">
            <span className="material-symbols-outlined text-[28px]">local_shipping</span>
          </div>
          <div>
            <h1 className="text-xl sm:text-2xl font-bold text-on-surface">Field Asset Orders</h1>
            <p className="text-xs text-on-surface-variant">
              {farmLabel} • Field: <span className="font-semibold">{selectedField?.name || fieldId}</span>
            </p>
          </div>
        </div>
        <Link
          to={`${prefix}/fields/${encodeURIComponent(fieldId || '')}/asset-supply`}
          className="h-10 px-4 rounded-xl bg-blue-600 hover:bg-blue-700 text-white text-xs font-bold inline-flex items-center gap-1.5 no-underline"
        >
          <span className="material-symbols-outlined text-[18px]">add</span>
          <span>New Asset Request</span>
        </Link>
      </div>

      {/* Status Filter Pills */}
      <div className="flex flex-wrap gap-2">
        {FILTER_TABS.map((tab) => (
          <button
            key={tab.label}
            type="button"
            onClick={() => setStatusFilter(tab.value)}
            className={`px-3.5 py-1.5 rounded-full text-xs font-bold border transition-colors ${
              statusFilter === tab.value
                ? 'bg-[#07254d] text-white border-[#07254d]'
                : 'bg-surface-container-lowest text-on-surface border-outline-variant/30 hover:bg-surface-container'
            }`}
          >
            {tab.label}
          </button>
        ))}
      </div>

      {error && (
        <div className="p-4 rounded-2xl bg-error/10 border border-error/30 text-xs text-error font-semibold">{error}</div>
      )}

      {loading ? (
        <AgricultureLoader mode="section" message="Loading field asset orders..." submessage="Checking request and supply status" />
      ) : orders.length === 0 ? (
        <div className="p-12 text-center bg-surface-container-lowest rounded-3xl border border-outline-variant/30">
          <span className="material-symbols-outlined text-[40px] text-on-surface-variant mb-2">inbox</span>
          <p className="text-sm font-bold text-on-surface">No asset orders found for this field</p>
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          {orders.map((order) => (
            <button
              key={order.orderId}
              type="button"
              onClick={() => setSelectedOrder(order)}
              className={`text-left rounded-3xl p-5 border transition-all space-y-3 bg-surface-container-lowest ${
                selectedOrder?.orderId === order.orderId
                  ? 'border-blue-600 ring-2 ring-blue-500/20'
                  : 'border-outline-variant/30 hover:border-blue-300'
              }`}
            >
              <div className="flex items-start justify-between gap-2">
                <div>
                  <p className="font-mono text-sm font-bold text-on-surface">{order.orderId}</p>
                  <p className="text-xs text-on-surface-variant">{order.farmName} • {order.fieldName}</p>
                </div>
                <span className={`px-2.5 py-1 rounded-full text-[11px] font-bold border ${STATUS_BADGE[order.status]}`}>
                  {order.status.replace('_', ' ')}
                </span>
              </div>
              <div className="flex flex-wrap gap-2">
                {order.items.slice(0, 4).map((i) => (
                  <span key={i.itemId} className="px-2.5 py-1 rounded-lg bg-surface-container-low text-[11px] font-semibold">
                    {i.assetName}: {i.suppliedQuantity}/{i.requestedQuantity} {i.unit}
                  </span>
                ))}
              </div>
              <div className="flex items-center justify-between text-[11px] text-on-surface-variant pt-2 border-t border-outline-variant/20">
                <span className="truncate">{order.latestMessage || '—'}</span>
                <span>{order.createdAt?.slice(0, 10)}</span>
              </div>
            </button>
          ))}
        </div>
      )}

      {/* Selected Order Detail & Farmer Confirmation Drawer */}
      {selectedOrder && (
        <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 border border-outline-variant/30 space-y-4">
          <div className="flex items-center justify-between flex-wrap gap-2">
            <h2 className="text-lg font-bold text-on-surface">Order Tracking: {selectedOrder.orderId}</h2>
            <div className="flex items-center gap-2">
              {confirmBusy && <AgricultureLoader mode="compact" message="Recording confirmation..." className="text-emerald-700" />}
              <span className={`px-3 py-1 rounded-full text-xs font-bold border ${STATUS_BADGE[selectedOrder.status]}`}>
                {selectedOrder.status.replace('_', ' ')}
              </span>
            </div>
          </div>

          {!isOwner && (selectedOrder.status === 'SENT' || selectedOrder.status === 'PARTIALLY_SENT') && (
            <input
              type="text"
              value={confirmNote}
              onChange={(e) => setConfirmNote(e.target.value)}
              placeholder="Note (required for NOT_RECEIVED or RETURNED)"
              className="w-full max-w-md h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs"
            />
          )}

          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-outline-variant/30 text-on-surface-variant">
                  <th className="py-2 pr-3">Asset</th>
                  <th className="py-2 pr-3">Requested</th>
                  <th className="py-2 pr-3">Supplied</th>
                  <th className="py-2 pr-3">Received</th>
                  <th className="py-2 pr-3">Not Received</th>
                  <th className="py-2 pr-3">Returned</th>
                  <th className="py-2 pr-3">Outstanding</th>
                  {!isOwner && <th className="py-2">Confirm Receipt</th>}
                </tr>
              </thead>
              <tbody>
                {selectedOrder.items.map((item) => {
                  const remainingToConfirm = getRemainingToConfirm(item);
                  const activeQty = confirmQtyMap[item.itemId] ?? remainingToConfirm;
                  return (
                  <tr key={item.itemId} className="border-b border-outline-variant/20">
                    <td className="py-2.5 pr-3 font-semibold">{item.assetName}</td>
                    <td className="py-2.5 pr-3">{item.requestedQuantity} {item.unit}</td>
                    <td className="py-2.5 pr-3">{item.suppliedQuantity} {item.unit}</td>
                    <td className="py-2.5 pr-3 text-emerald-700 font-semibold">{item.receivedQuantity}</td>
                    <td className="py-2.5 pr-3 text-amber-700">{item.notReceivedQuantity}</td>
                    <td className="py-2.5 pr-3 text-rose-700">{item.returnedQuantity}</td>
                    <td className="py-2.5 pr-3 font-bold">{item.outstandingQuantity}</td>
                    {!isOwner && (
                      <td className="py-2.5">
                        {(selectedOrder.status === 'SENT' || selectedOrder.status === 'PARTIALLY_SENT') && remainingToConfirm > 0 ? (
                          <div className="flex flex-wrap items-center gap-1.5">
                            <input
                              type="number"
                              min={0.01}
                              max={remainingToConfirm}
                              step="any"
                              value={activeQty}
                              onChange={(e) => setConfirmQtyMap((prev) => ({ ...prev, [item.itemId]: Number(e.target.value) }))}
                              aria-label={`Confirm quantity for ${item.assetName}`}
                              className="w-16 h-6 px-1.5 rounded border border-outline-variant/40 text-[11px] font-semibold"
                            />
                            <button
                              type="button"
                              disabled={confirmBusy}
                              onClick={() => handleConfirm(selectedOrder, item.itemId, 'RECEIVED', remainingToConfirm)}
                              className="px-2 py-1 rounded-lg bg-emerald-600 text-white font-bold text-[10px]"
                            >
                              Received
                            </button>
                            <button
                              type="button"
                              disabled={confirmBusy}
                              onClick={() => handleConfirm(selectedOrder, item.itemId, 'NOT_RECEIVED', remainingToConfirm)}
                              className="px-2 py-1 rounded-lg bg-amber-600 text-white font-bold text-[10px]"
                            >
                              Not Received
                            </button>
                            <button
                              type="button"
                              disabled={confirmBusy}
                              onClick={() => handleConfirm(selectedOrder, item.itemId, 'RETURNED', remainingToConfirm)}
                              className="px-2 py-1 rounded-lg bg-rose-600 text-white font-bold text-[10px]"
                            >
                              Returned
                            </button>
                          </div>
                        ) : (selectedOrder.status === 'SENT' || selectedOrder.status === 'PARTIALLY_SENT') && item.suppliedQuantity > 0 ? (
                          <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-800 font-bold text-[10px]">
                            All {item.suppliedQuantity} {item.unit} confirmed
                          </span>
                        ) : (
                          <span className="text-on-surface-variant">Awaiting supply</span>
                        )}
                      </td>
                    )}
                  </tr>
                  );
                })}
              </tbody>
            </table>
          </div>

          <div className="space-y-2 pt-2">
            <h3 className="text-xs font-bold uppercase text-on-surface-variant">Status & Supply History</h3>
            <ul className="space-y-1.5">
              {selectedOrder.history.map((h) => (
                <li key={h.historyId} className="text-xs p-2.5 rounded-xl bg-surface-container-low flex flex-wrap justify-between gap-2">
                  <span>
                    <strong className="text-on-surface">{h.toStatus?.replace('_', ' ')}</strong> — {h.message}
                  </span>
                  <span className="text-on-surface-variant font-mono text-[11px]">{h.createdAt?.slice(0, 19).replace('T', ' ')}</span>
                </li>
              ))}
            </ul>
          </div>
        </div>
      )}
    </div>
  );
};
