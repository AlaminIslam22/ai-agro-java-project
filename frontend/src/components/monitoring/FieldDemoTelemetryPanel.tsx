import React, { useEffect, useState } from 'react';
import { apiClient } from '../../services/apiClient';
import {
  monitoringService,
  type DemoTelemetrySnapshot,
  type MonitoringRecord,
} from '../../services/monitoringService';
import { startGuardedInterval } from '../../utils/guardedInterval';

interface Props { farmId: string; fieldId: string }

/** Real telemetry polling interval (20 s). */
export const DEMO_TELEMETRY_REFRESH_INTERVAL_MS = 20_000;
/** Readings older than 2 minutes mark the ESP32 device as offline. */
export const SENSOR_OFFLINE_THRESHOLD_MS = 120_000;

export type SensorConnectionState = 'WAITING' | 'ONLINE' | 'OFFLINE';
export type AgroAiDataMode = 'PRODUCTION' | 'TESTING';

const DEMO_LABELS: Record<string, string> = {
  TEMPERATURE: 'Temperature',
  HUMIDITY: 'Humidity',
  NITROGEN: 'Nitrogen (N)',
  PHOSPHORUS: 'Phosphorus (P)',
  POTASSIUM: 'Potassium (K)',
  PH: 'Soil pH',
  RAINFALL: 'Rainfall',
};

function readingTimestampMs(reading: MonitoringRecord | null): number | null {
  if (!reading) return null;
  if (typeof reading.observedAtEpochMs === 'number' && Number.isFinite(reading.observedAtEpochMs)) {
    return reading.observedAtEpochMs;
  }
  if (typeof reading.observedAt === 'string') {
    const parsed = Date.parse(reading.observedAt);
    return Number.isFinite(parsed) ? parsed : null;
  }
  return null;
}

function formatTimestamp(ms: number | null): string | null {
  if (ms === null) return null;
  return new Date(ms).toLocaleString('en-US', {
    year: 'numeric',
    month: 'short',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
}

function extractDeviceId(readings: Array<MonitoringRecord | null>): string | null {
  for (const r of readings) {
    if (!r) continue;
    if (typeof r.sensorId === 'string' && r.sensorId.includes(':')) {
      return r.sensorId.split(':')[0];
    }
    if (typeof r.submittedByUid === 'string' && r.submittedByUid.startsWith('device:')) {
      return r.submittedByUid.slice('device:'.length);
    }
  }
  return null;
}

function soilConditionLabel(value: number | null): string {
  if (value === null) return 'No soil moisture reading yet';
  if (value < 30) return 'Dry';
  if (value <= 70) return 'Optimal';
  return 'Wet';
}

export const computeSensorConnectionState = (
  latestTimestampMs: number | null,
  nowMs: number = Date.now(),
): SensorConnectionState => {
  if (latestTimestampMs === null) return 'WAITING';
  return nowMs - latestTimestampMs <= SENSOR_OFFLINE_THRESHOLD_MS ? 'ONLINE' : 'OFFLINE';
};

export const FieldDemoTelemetryPanel: React.FC<Props> = ({ farmId, fieldId }) => {
  const [dataMode, setDataMode] = useState<AgroAiDataMode>('PRODUCTION');
  const [soilMoisture, setSoilMoisture] = useState<MonitoringRecord | null>(null);
  const [temperature, setTemperature] = useState<MonitoringRecord | null>(null);
  const [humidity, setHumidity] = useState<MonitoringRecord | null>(null);
  const [demoSnapshot, setDemoSnapshot] = useState<DemoTelemetrySnapshot | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);

  useEffect(() => {
    let active = true;
    let controller: AbortController | null = null;
    setSoilMoisture(null);
    setTemperature(null);
    setHumidity(null);
    setDemoSnapshot(null);
    setLoading(true);
    setError(false);

    const refresh = async () => {
      if (!active) return;
      controller = new AbortController();
      try {
        // Resolve active backend data mode (defaults safely to PRODUCTION if unavailable).
        let activeMode: AgroAiDataMode = 'PRODUCTION';
        try {
          const modeRes = await apiClient.get<{ data?: { dataMode?: string } }>('/health/data-mode', {
            signal: controller.signal,
          });
          if (modeRes.data?.data?.dataMode === 'TESTING') {
            activeMode = 'TESTING';
          }
        } catch {
          activeMode = 'PRODUCTION';
        }
        if (!active) return;
        setDataMode(activeMode);

        // Always fetch genuine ESP32 telemetry from persisted storage.
        const res = await monitoringService.telemetry(farmId, fieldId);
        if (!active) return;
        const realReadings = (res.data || []).filter(
          (r) =>
            r.source === 'SENSOR' &&
            String(r.farmId || farmId) === farmId &&
            String(r.fieldId || fieldId) === fieldId,
        );
        setSoilMoisture(
          realReadings.find(
            (r) => r.measurementType === 'SOIL_MOISTURE' && String(r.sensorId || '').endsWith(':FC-28'),
          ) || null,
        );
        setTemperature(
          realReadings.find(
            (r) => r.measurementType === 'AIR_TEMPERATURE' && String(r.sensorId || '').endsWith(':DHT11'),
          ) || null,
        );
        setHumidity(
          realReadings.find(
            (r) => r.measurementType === 'RELATIVE_HUMIDITY' && String(r.sensorId || '').endsWith(':DHT11'),
          ) || null,
        );

        // In TESTING MODE only, fetch supplementary demo provider inputs for AI testing.
        // Never overwrite real FC-28 / DHT11 cards above.
        if (activeMode === 'TESTING') {
          try {
            const demoRes = await monitoringService.demoTelemetry(farmId, fieldId, controller.signal);
            const demo = demoRes.data;
            if (
              active &&
              demo?.source === 'SIMULATED' &&
              demo.isDemo === true &&
              demo.farmId === farmId &&
              demo.fieldId === fieldId
            ) {
              setDemoSnapshot(demo);
            }
          } catch {
            if (active) setDemoSnapshot(null);
          }
        } else {
          setDemoSnapshot(null);
        }

        setError(false);
      } catch {
        if (active && !controller?.signal.aborted) setError(true);
      } finally {
        if (active) setLoading(false);
      }
    };

    const stopPolling = startGuardedInterval(refresh, DEMO_TELEMETRY_REFRESH_INTERVAL_MS);
    return () => {
      active = false;
      stopPolling();
      controller?.abort();
    };
  }, [farmId, fieldId]);

  const soilValue = typeof (soilMoisture?.rawValue ?? soilMoisture?.value) === 'number'
    ? Number(soilMoisture?.rawValue ?? soilMoisture?.value)
    : null;
  const tempValue = typeof (temperature?.rawValue ?? temperature?.value) === 'number'
    ? Number(temperature?.rawValue ?? temperature?.value)
    : null;
  const humidityValue = typeof (humidity?.rawValue ?? humidity?.value) === 'number'
    ? Number(humidity?.rawValue ?? humidity?.value)
    : null;

  const soilTimeMs = readingTimestampMs(soilMoisture);
  const tempTimeMs = readingTimestampMs(temperature);
  const humidityTimeMs = readingTimestampMs(humidity);

  const timestamps = [soilTimeMs, tempTimeMs, humidityTimeMs].filter((t): t is number => t !== null);
  const latestTimeMs = timestamps.length > 0 ? Math.max(...timestamps) : null;
  const connectionState = computeSensorConnectionState(latestTimeMs);
  const deviceId = extractDeviceId([soilMoisture, temperature, humidity]);

  const statusBadge =
    connectionState === 'ONLINE'
      ? { label: 'ONLINE', className: 'border-emerald-400 bg-emerald-100 text-emerald-900' }
      : connectionState === 'OFFLINE'
        ? { label: 'OFFLINE', className: 'border-rose-300 bg-rose-100 text-rose-900' }
        : { label: 'WAITING FOR FIRST READING', className: 'border-slate-300 bg-slate-100 text-slate-800' };

  const supplementaryDemoItems = (demoSnapshot?.measurements || []).filter((m) => {
    if (m.measurementType === 'TEMPERATURE' && tempValue !== null) return false;
    if (m.measurementType === 'HUMIDITY' && humidityValue !== null) return false;
    return true;
  });

  return (
    <section
      aria-label="Real ESP32 sensor readings"
      className="rounded-2xl border border-emerald-200 bg-emerald-50/40 p-4 sm:p-5 space-y-4"
    >
      <header className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-on-surface">Field sensor readings</h2>
          <p className="mt-1 text-xs text-on-surface-variant">
            Real persisted telemetry from the registered ESP32 device ({deviceId || 'unregistered / awaiting data'} · Field {fieldId}).
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span
            className={`inline-flex items-center rounded-full border px-2.5 py-1 text-[10px] font-extrabold tracking-wide ${
              dataMode === 'TESTING'
                ? 'border-amber-400 bg-amber-100 text-amber-900'
                : 'border-emerald-500/50 bg-white text-emerald-900'
            }`}
          >
            {dataMode === 'TESTING' ? 'TESTING MODE' : 'PRODUCTION MODE'}
          </span>
          <span className={`inline-flex items-center rounded-full border px-2.5 py-1 text-[10px] font-extrabold tracking-wide ${statusBadge.className}`}>
            {statusBadge.label}
          </span>
        </div>
      </header>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-semibold text-rose-800">
          Unable to load live sensor readings from the backend. No simulated fallback values are displayed.
        </div>
      )}

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
        <article className="rounded-xl border border-emerald-200 bg-white p-3">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-xs font-semibold text-on-surface">Soil moisture</h3>
            <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[9px] font-bold text-emerald-900">ESP32 · FC-28</span>
          </div>
          <p className="mt-2 text-xl font-bold text-on-surface">
            {soilValue === null ? '—' : `${soilValue} %`}
          </p>
          <p className="mt-1 text-[10px] text-on-surface-variant">
            {soilConditionLabel(soilValue)}
            {soilTimeMs !== null ? ` · ${formatTimestamp(soilTimeMs)}` : ''}
          </p>
        </article>

        <article className="rounded-xl border border-sky-200 bg-white p-3">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-xs font-semibold text-on-surface">Temperature</h3>
            <span className="rounded-full bg-sky-100 px-2 py-0.5 text-[9px] font-bold text-sky-900">ESP32 · DHT11</span>
          </div>
          <p className="mt-2 text-xl font-bold text-on-surface">
            {tempValue === null ? '—' : `${tempValue} °C`}
          </p>
          <p className="mt-1 text-[10px] text-on-surface-variant">
            {tempValue === null
              ? 'No real temperature reading received yet.'
              : `Measured ${formatTimestamp(tempTimeMs)}`}
          </p>
        </article>

        <article className="rounded-xl border border-indigo-200 bg-white p-3">
          <div className="flex items-center justify-between gap-2">
            <h3 className="text-xs font-semibold text-on-surface">Humidity</h3>
            <span className="rounded-full bg-indigo-100 px-2 py-0.5 text-[9px] font-bold text-indigo-900">ESP32 · DHT11</span>
          </div>
          <p className="mt-2 text-xl font-bold text-on-surface">
            {humidityValue === null ? '—' : `${humidityValue} %`}
          </p>
          <p className="mt-1 text-[10px] text-on-surface-variant">
            {humidityValue === null
              ? 'No real humidity reading received yet.'
              : `Measured ${formatTimestamp(humidityTimeMs)}`}
          </p>
        </article>
      </div>

      {dataMode === 'TESTING' && supplementaryDemoItems.length > 0 && (
        <div className="rounded-xl border border-amber-300/70 bg-amber-50/70 p-3 space-y-2">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h3 className="text-xs font-bold text-amber-950">Supplementary Demo AI Inputs (TESTING MODE)</h3>
            <span className="rounded-full bg-amber-100 border border-amber-400/60 px-2 py-0.5 text-[9px] font-extrabold text-amber-900">
              DEMO_PROVIDER · AI ELIGIBLE
            </span>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-5 gap-2">
            {supplementaryDemoItems.map((m) => (
              <div key={m.measurementType} className="rounded-lg border border-amber-200 bg-white p-2">
                <p className="text-[10px] font-semibold text-on-surface-variant">{DEMO_LABELS[m.measurementType] || m.measurementType}</p>
                <p className="mt-0.5 text-sm font-bold text-on-surface">
                  {m.value} <span className="text-[10px] font-normal">{m.unit}</span>
                </p>
              </div>
            ))}
          </div>
        </div>
      )}

      <footer className="flex flex-wrap items-center justify-between gap-2 text-[10px] text-on-surface-variant" aria-live="polite">
        <span>
          {loading && latestTimeMs === null
            ? 'Loading live sensor readings…'
            : connectionState === 'WAITING'
              ? 'Waiting for first real ESP32 reading.'
              : connectionState === 'ONLINE'
                ? 'Live sensor feed active (fresh within 2 minutes).'
                : 'Sensor offline (last reading older than 2 minutes).'}
        </span>
        <span>{latestTimeMs !== null ? `Last reading: ${formatTimestamp(latestTimeMs)}` : ''}</span>
      </footer>
    </section>
  );
};
