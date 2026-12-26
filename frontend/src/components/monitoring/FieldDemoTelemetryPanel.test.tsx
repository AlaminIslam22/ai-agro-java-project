import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import {
  DEMO_TELEMETRY_REFRESH_INTERVAL_MS,
  FieldDemoTelemetryPanel,
  SENSOR_OFFLINE_THRESHOLD_MS,
  computeSensorConnectionState,
} from './FieldDemoTelemetryPanel';

describe('FieldDemoTelemetryPanel (real ESP32 FC-28 + DHT11)', () => {
  it('renders real sensor cards with honest empty states and zero simulated/demo values', () => {
    const html = renderToStaticMarkup(<FieldDemoTelemetryPanel farmId="farm-1" fieldId="field-1" />);

    expect(html).toContain('Soil moisture');
    expect(html).toContain('Temperature');
    expect(html).toContain('Humidity');
    expect(html).toContain('ESP32 · FC-28');
    expect(html).toContain('ESP32 · DHT11');
    expect(html).toContain('No real temperature reading received yet.');
    expect(html).toContain('No real humidity reading received yet.');
    expect(html).toContain('WAITING FOR FIRST READING');
    expect(html).not.toContain('DEMO / SIMULATED');
    expect(html).not.toContain('SIMULATED');
    expect(DEMO_TELEMETRY_REFRESH_INTERVAL_MS).toBe(20_000);
  });

  it('computes ONLINE, OFFLINE, and WAITING connection states from real timestamps', () => {
    const now = 1_700_000_000_000;
    expect(computeSensorConnectionState(null, now)).toBe('WAITING');
    expect(computeSensorConnectionState(now - 30_000, now)).toBe('ONLINE');
    expect(computeSensorConnectionState(now - SENSOR_OFFLINE_THRESHOLD_MS - 1, now)).toBe('OFFLINE');
  });
});
