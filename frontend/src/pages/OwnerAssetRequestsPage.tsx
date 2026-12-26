import React, { useEffect, useState } from 'react';
import { useFarm } from '../context/FarmContext';
import { AgricultureLoader } from '../components/common/AgricultureLoader';
import { assetService } from '../services/assetService';
import type { AssetOrder, AssetOrderStatus } from '../types/assetSupply';

const STATUS_BADGE: Record<AssetOrderStatus, string> = {
  PENDING: 'bg-amber-100 text-amber-800',
  APPROVED: 'bg-blue-100 text-blue-800',
  PROCESSING: 'bg-purple-100 text-purple-800',
  PARTIALLY_SENT: 'bg-orange-100 text-orange-800',
  SENT: 'bg-emerald-100 text-emerald-800',
  CANCELLED: 'bg-slate-100 text-slate-700',
  REJECTED: 'bg-rose-100 text-rose-800',
};

export const OwnerAssetRequestsPage: React.FC = () => {
  const { activeFarm } = useFarm();
  const [orders, setOrders] = useState<AssetOrder[]>([]);
  const [statusFilter, setStatusFilter] = useState<AssetOrderStatus | ''>('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [messageMap, setMessageMap] = useState<Record<string, string>>({});
  const [partialQty, setPartialQty] = useState<Record<string, number>>({});
  const [busyId, setBusyId] = useState<string | null>(null);

  const load = async () => {
    if (!activeFarm?.farmId) return;
    setLoading(true);
    setError(null);
    try {
      const resp = await assetService.listFarmOrders(activeFarm.farmId, statusFilter);
      setOrders(resp.data || []);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to load farm asset requests.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [activeFarm?.farmId, statusFilter]);

  const applyAction = async (order: AssetOrder, targetStatus: AssetOrderStatus) => {
    if (!activeFarm?.farmId) return;
    setBusyId(order.orderId);
    setError(null);
    try {
      const itemUpdates =
        targetStatus === 'PARTIALLY_SENT'
          ? order.items.map((item) => ({
              itemId: item.itemId,
              suppliedQuantity: partialQty[item.itemId] ?? item.suppliedQuantity,
            }))
          : undefined;
      await assetService.updateOrderStatus(activeFarm.farmId, order.orderId, {
        targetStatus,
        message: messageMap[order.orderId] || undefined,
        supplyDate: targetStatus === 'SENT' || targetStatus === 'PARTIALLY_SENT' ? new Date().toISOString().slice(0, 10) : undefined,
        itemUpdates,
      });
      await load();
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Action failed.');
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-5 max-w-[1500px] mx-auto pb-12">
      <div className="bg-surface-container-lowest rounded-3xl p-5 sm:p-6 border border-outline-variant/30 flex flex-wrap items-center justify-between gap-4">
        <div className="flex items-center gap-3">
          <div className="w-12 h-12 rounded-2xl bg-blue-100 text-blue-700 flex items-center justify-center">
            <span className="material-symbols-outlined text-[28px]">inventory_2</span>
          </div>
          <div>
            <h1 className="text-xl sm:text-2xl font-bold text-on-surface">Asset Requests Management</h1>
            <p className="text-xs text-on-surface-variant">{activeFarm?.name || 'Select a farm'}</p>
          </div>
        </div>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value as AssetOrderStatus | '')}
          className="h-10 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs font-bold"
        >
          <option value="">All Statuses</option>
          <option value="PENDING">PENDING</option>
          <option value="APPROVED">APPROVED</option>
          <option value="PROCESSING">PROCESSING</option>
          <option value="PARTIALLY_SENT">PARTIALLY SENT</option>
          <option value="SENT">SENT</option>
          <option value="CANCELLED">CANCELLED</option>
          <option value="REJECTED">REJECTED</option>
        </select>
      </div>

      {error && (
        <div className="p-4 rounded-2xl bg-error/10 border border-error/30 text-xs text-error font-semibold">{error}</div>
      )}

      {loading ? (
        <AgricultureLoader mode="section" message="Loading farm asset requests..." submessage="Fetching pending and active orders" />
      ) : orders.length === 0 ? (
        <div className="p-12 text-center bg-surface-container-lowest rounded-3xl border border-outline-variant/30">
          <p className="text-sm font-bold text-on-surface">No asset requests yet for this farm</p>
        </div>
      ) : (
        <div className="space-y-4">
          {orders.map((order) => (
            <div key={order.orderId} className="bg-surface-container-lowest rounded-3xl p-5 border border-outline-variant/30 space-y-4">
              <div className="flex flex-wrap items-start justify-between gap-3">
                <div>
                  <div className="flex items-center gap-2">
                    <span className="font-mono text-sm font-bold">{order.orderId}</span>
                    <span className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${STATUS_BADGE[order.status]}`}>
                      {order.status.replace('_', ' ')}
                    </span>
                    <span className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${order.priority === 'URGENT' ? 'bg-rose-100 text-rose-800' : 'bg-slate-100 text-slate-600'}`}>
                      {order.priority}
                    </span>
                  </div>
                  <p className="text-xs text-on-surface-variant mt-1">
                    {order.fieldName} • Requested by {order.farmerName || order.farmerId} • {order.createdAt?.slice(0, 10)}
                  </p>
                </div>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-2">
                {order.items.map((item) => (
                  <div key={item.itemId} className="p-3 rounded-2xl bg-surface-container-low text-xs space-y-1">
                    <p className="font-bold">{item.assetName}</p>
                    <p className="text-on-surface-variant">
                      Req: {item.requestedQuantity} • Sup: {item.suppliedQuantity} • Rec: {item.receivedQuantity} {item.unit}
                    </p>
                    {(order.status === 'APPROVED' || order.status === 'PROCESSING' || order.status === 'PARTIALLY_SENT') && (
                      <label className="flex items-center gap-2 pt-1">
                        <span className="text-[10px] font-semibold">Supply Qty:</span>
                        <input
                          type="number"
                          min={0}
                          step="any"
                          value={partialQty[item.itemId] ?? item.suppliedQuantity}
                          onChange={(e) => setPartialQty((p) => ({ ...p, [item.itemId]: Number(e.target.value) }))}
                          className="w-20 h-7 px-2 rounded-lg bg-white border border-outline-variant/40 text-xs"
                        />
                      </label>
                    )}
                  </div>
                ))}
              </div>

              {order.status !== 'SENT' && order.status !== 'CANCELLED' && order.status !== 'REJECTED' && (
                <div className="flex flex-wrap items-center gap-2 pt-2 border-t border-outline-variant/20">
                  <input
                    type="text"
                    placeholder="Optional update message..."
                    value={messageMap[order.orderId] || ''}
                    onChange={(e) => setMessageMap((m) => ({ ...m, [order.orderId]: e.target.value }))}
                    className="h-9 px-3 rounded-xl bg-surface-container-low border border-outline-variant/30 text-xs flex-1 min-w-[180px]"
                  />
                  {order.status === 'PENDING' && (
                    <>
                      <button type="button" disabled={busyId === order.orderId} onClick={() => applyAction(order, 'APPROVED')} className="h-9 px-3.5 rounded-xl bg-blue-600 text-white text-xs font-bold">Approve</button>
                      <button type="button" disabled={busyId === order.orderId} onClick={() => applyAction(order, 'REJECTED')} className="h-9 px-3.5 rounded-xl bg-rose-600 text-white text-xs font-bold">Reject</button>
                    </>
                  )}
                  {order.status === 'APPROVED' && (
                    <button type="button" disabled={busyId === order.orderId} onClick={() => applyAction(order, 'PROCESSING')} className="h-9 px-3.5 rounded-xl bg-purple-600 text-white text-xs font-bold">Mark Processing</button>
                  )}
                  {(order.status === 'APPROVED' || order.status === 'PROCESSING' || order.status === 'PARTIALLY_SENT') && (
                    <>
                      <button type="button" disabled={busyId === order.orderId} onClick={() => applyAction(order, 'PARTIALLY_SENT')} className="h-9 px-3.5 rounded-xl bg-orange-500 text-white text-xs font-bold">Record Partial Supply</button>
                      <button type="button" disabled={busyId === order.orderId} onClick={() => applyAction(order, 'SENT')} className="h-9 px-3.5 rounded-xl bg-emerald-600 text-white text-xs font-bold">Mark Sent</button>
                    </>
                  )}
                  {busyId === order.orderId ? (
                    <AgricultureLoader mode="compact" message="Updating order..." className="text-blue-700" />
                  ) : (
                    <button type="button" onClick={() => applyAction(order, 'CANCELLED')} className="h-9 px-3 rounded-xl bg-slate-200 text-slate-800 text-xs font-bold">Cancel</button>
                  )}
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
