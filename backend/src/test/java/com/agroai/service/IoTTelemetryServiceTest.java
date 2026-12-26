package com.agroai.service;

import com.agroai.config.FirebaseConfig;
import com.agroai.dto.IoTTelemetryRequest;
import com.agroai.model.Field;
import com.agroai.model.FieldSource;
import com.agroai.model.FieldStatus;
import com.agroai.monitoring.MonitoringAuthorizationService;
import com.agroai.repository.FieldMonitoringRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.repository.IoTDeviceRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class IoTTelemetryServiceTest {
    @Test
    void newlyPersistedDeviceTelemetryRequestsAutomaticFieldEvaluation() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        var analyses = mock(AgriculturalAnalysisService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        when(monitoring.find(eq("soil_telemetry"), anyString())).thenReturn(Optional.empty());
        var service = new SoilTelemetryService(monitoring, auth, null, null, analyses);

        service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a",
                new IoTTelemetryRequest("sample-auto", Instant.now().minusSeconds(1), 42.0));

        verify(analyses).triggerAutomaticEvaluation("farm-1", "farm-1--plot-a", "device:dev-a");
        verify(monitoring).createWithActivity(eq("soil_telemetry"), anyString(), anyMap(), anyMap());
    }

    @Test
    void replayedDeviceSampleDoesNotTriggerAnotherAutomaticEvaluation() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        var analyses = mock(AgriculturalAnalysisService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        var sampleTime = Instant.parse("2026-12-16T10:00:00Z");
        String clientEventId = "sample-replay:moisture";
        String id = "telemetry_" + java.util.UUID.nameUUIDFromBytes(
                ("farm-1|farm-1--plot-a|device:dev-a|" + clientEventId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        when(monitoring.find("soil_telemetry", id)).thenReturn(Optional.of(java.util.Map.of(
                "telemetryId", id, "submittedByUid", "device:dev-a", "rawValue", 42.0,
                "measurementType", "SOIL_MOISTURE", "unit", "%", "observedAt", sampleTime.toString(),
                "source", "SENSOR", "sensorId", "dev-a:FC-28")));
        var service = new SoilTelemetryService(monitoring, auth, null, null, analyses);

        service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a",
                new IoTTelemetryRequest("sample-replay", sampleTime, 42.0));

        verify(monitoring, never()).createWithActivity(eq("soil_telemetry"), anyString(), anyMap(), anyMap());
        verify(analyses, never()).triggerAutomaticEvaluation(anyString(), anyString(), anyString());
    }

    @Test
    void automaticEvaluationFailureDoesNotRejectAlreadyPersistedDeviceTelemetry() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        var analyses = mock(AgriculturalAnalysisService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        when(monitoring.find(eq("soil_telemetry"), anyString())).thenReturn(Optional.empty());
        doThrow(new IllegalStateException("analysis store unavailable"))
                .when(analyses).triggerAutomaticEvaluation("farm-1", "farm-1--plot-a", "device:dev-a");
        var service = new SoilTelemetryService(monitoring, auth, null, null, analyses);

        var readings = service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a",
                new IoTTelemetryRequest("sample-analysis-outage", Instant.now().minusSeconds(1), 39.0));

        assertEquals(1, readings.size());
        assertEquals(39.0, readings.get(0).get("rawValue"));
        verify(monitoring).createWithActivity(eq("soil_telemetry"), anyString(), anyMap(), anyMap());
    }

    @Test
    void validRegisteredIotSampleUsesExistingFieldTelemetryStore() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var fields = mock(FieldRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        field.setSource(FieldSource.AUTOMATIC_IOT);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        when(monitoring.find(eq("soil_telemetry"), anyString())).thenReturn(Optional.empty());
        var service = new SoilTelemetryService(monitoring, auth, fields, null);

        var saved = service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a",
                new IoTTelemetryRequest("sample-1", Instant.now().minusSeconds(1), 42.0));

        assertEquals(1, saved.size());
        assertEquals("farm-1--plot-a", saved.get(0).get("fieldId"));
        assertEquals("device:dev-a", saved.get(0).get("submittedByUid"));
        assertEquals("SOIL_MOISTURE", saved.get(0).get("measurementType"));
        assertEquals(42.0, saved.get(0).get("rawValue"));
        verify(monitoring).createWithActivity(eq("soil_telemetry"), anyString(), anyMap(), anyMap());
        verify(auth).requireDeviceWriteAccess("farm-1", "farm-1--plot-a");
    }

    @Test
    void rejectsCrossFarmAndRegularFieldAndInvalidSensorReadings() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var fields = mock(FieldRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        var service = new SoilTelemetryService(monitoring, auth, fields, null);
        var sample = new IoTTelemetryRequest("sample-1", Instant.now(), 42.0);
        when(auth.requireDeviceWriteAccess("farm-2", "farm-1--plot-a")).thenThrow(new RuntimeException("cross farm"));
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenThrow(new RuntimeException("regular or inactive field"));
        assertThrows(RuntimeException.class, () -> service.submitFromIoTDevice("farm-2", "farm-1--plot-a", "dev-a", sample));
        assertThrows(RuntimeException.class, () -> service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a", sample));

        reset(auth);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(
                new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0));
        var invalid = new IoTTelemetryRequest("sample-2", Instant.now(), 101.0);
        assertThrows(IllegalArgumentException.class, () -> service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a", invalid));
        verify(monitoring, never()).createWithActivity(anyString(), anyString(), anyMap(), anyMap());
    }

    @Test
    void persistsSoilMoistureTemperatureAndHumidityFromRealDht11Payload() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var fields = mock(FieldRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        field.setSource(FieldSource.AUTOMATIC_IOT);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        when(monitoring.find(eq("soil_telemetry"), anyString())).thenReturn(Optional.empty());
        var service = new SoilTelemetryService(monitoring, auth, fields, null);

        var saved = service.submitFromIoTDevice("farm-1", "farm-1--plot-a", "dev-a",
                new IoTTelemetryRequest("sample-dht11-1", Instant.now().minusSeconds(1), 44.0, 29.0, 72.0));

        assertEquals(3, saved.size());
        assertEquals("SOIL_MOISTURE", saved.get(0).get("measurementType"));
        assertEquals("dev-a:FC-28", saved.get(0).get("sensorId"));
        assertEquals("AIR_TEMPERATURE", saved.get(1).get("measurementType"));
        assertEquals("dev-a:DHT11", saved.get(1).get("sensorId"));
        assertEquals(29.0, saved.get(1).get("rawValue"));
        assertEquals("RELATIVE_HUMIDITY", saved.get(2).get("measurementType"));
        assertEquals("dev-a:DHT11", saved.get(2).get("sensorId"));
        assertEquals(72.0, saved.get(2).get("rawValue"));
        verify(monitoring, times(3)).createWithActivity(eq("soil_telemetry"), anyString(), anyMap(), anyMap());
    }

    @Test
    void rejectsInvalidDht11TemperatureAndHumidityWithoutPersistingDefaults() {
        var monitoring = mock(FieldMonitoringRepository.class);
        var auth = mock(MonitoringAuthorizationService.class);
        Field field = new Field("farm-1--plot-a", "plot-a", "farm-1", "Plot A", 1.0);
        when(auth.requireDeviceWriteAccess("farm-1", "farm-1--plot-a")).thenReturn(field);
        var service = new SoilTelemetryService(monitoring, auth, null, null);
        Instant now = Instant.now().minusSeconds(1);

        assertThrows(IllegalArgumentException.class, () -> service.submitFromIoTDevice(
                "farm-1", "farm-1--plot-a", "dev-a", new IoTTelemetryRequest("s-temp-bad", now, 45.0, 99.0, 60.0)));
        assertThrows(IllegalArgumentException.class, () -> service.submitFromIoTDevice(
                "farm-1", "farm-1--plot-a", "dev-a", new IoTTelemetryRequest("s-hum-bad", now, 45.0, 25.0, 120.0)));
        assertThrows(IllegalArgumentException.class, () -> service.submitFromIoTDevice(
                "farm-1", "farm-1--plot-a", "dev-a", new IoTTelemetryRequest("s-temp-nan", now, 45.0, Double.NaN, 60.0)));
        verify(monitoring, never()).createWithActivity(anyString(), anyString(), anyMap(), anyMap());
    }
}
