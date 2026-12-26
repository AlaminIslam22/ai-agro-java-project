package com.agroai.perf;

import com.agroai.model.CropType;
import com.agroai.model.Farm;
import com.agroai.model.FarmStatus;
import com.agroai.model.Field;
import com.agroai.model.FieldStatus;
import com.agroai.monitoring.MonitoringAuthorizationService;
import com.agroai.repository.CursorPage;
import com.agroai.repository.FieldMonitoringRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.service.AgriculturalAnalysisService;
import com.agroai.service.AiInferenceClient;
import com.agroai.service.DiseaseAnalysisService;
import com.agroai.service.SoilTelemetryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Controlled latency & read-count benchmark using simulated Firestore/AI I/O delays
 * (20 ms per Firestore page/doc read, 50 ms per AI availability probe, 10 fields/farm).
 * Enabled only with -Dagroai.perf.bench=true so regular test runs stay fast.
 */
@EnabledIfSystemProperty(named = "agroai.perf.bench", matches = "true")
class PerformanceBenchmarkTest {

    private static final long FIRESTORE_RTT_MS = 20L;
    private static final long AI_AVAIL_RTT_MS = 50L;
    private static final int FIELD_COUNT = 10;
    private static final int ITERATIONS = 10;

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String stats(String label, long[] samplesMs, long dbReads, long aiCalls) {
        long[] copy = Arrays.copyOf(samplesMs, samplesMs.length);
        Arrays.sort(copy);
        double p50 = percentile(copy, 50);
        double p95 = percentile(copy, 95);
        double p99 = percentile(copy, 99);
        double avg = Arrays.stream(copy).average().orElse(0.0);
        return String.format("%s | avg=%.1fms p50=%.1fms p95=%.1fms p99=%.1fms | dbReads/req=%.1f aiCalls/req=%.1f",
                label, avg, p50, p95, p99,
                (double) dbReads / samplesMs.length,
                (double) aiCalls / samplesMs.length);
    }

    private static double percentile(long[] sorted, int pct) {
        if (sorted.length == 0) return 0;
        int idx = (int) Math.ceil((pct / 100.0) * sorted.length) - 1;
        return sorted[Math.max(0, Math.min(sorted.length - 1, idx))];
    }

    @Test
    void runControlledBenchmarks() throws Exception {
        String farmId = "farm-bench-0001";
        String uid = "user-bench-001";

        List<Field> fields = new ArrayList<>();
        for (int i = 1; i <= FIELD_COUNT; i++) {
            Field f = new Field(farmId + "--f-" + i, "f-" + i, farmId, "Field " + i, 2.5);
            f.setCropType(CropType.RICE);
            f.setStatus(FieldStatus.ACTIVE);
            fields.add(f);
        }

        AtomicLong dbReads = new AtomicLong();
        AtomicLong aiCalls = new AtomicLong();

        MonitoringAuthorizationService auth = mock(MonitoringAuthorizationService.class);
        when(auth.requireFarmReadAccess(eq(farmId), eq(uid))).thenAnswer(inv -> {
            dbReads.incrementAndGet();
            sleepQuietly(FIRESTORE_RTT_MS);
            Farm farm = new Farm();
            farm.setFarmId(farmId);
            farm.setStatus(FarmStatus.ACTIVE);
            return farm;
        });
        when(auth.requireReadAccess(eq(farmId), anyString(), eq(uid))).thenAnswer(inv -> {
            dbReads.incrementAndGet();
            sleepQuietly(FIRESTORE_RTT_MS);
            String fid = inv.getArgument(1);
            return fields.stream().filter(f -> f.getFieldId().equals(fid) || f.getLocalFieldId().equals(fid))
                    .findFirst().orElse(fields.get(0));
        });

        FieldRepository fieldRepo = mock(FieldRepository.class);
        when(fieldRepo.findByFarmId(eq(farmId))).thenAnswer(inv -> {
            dbReads.incrementAndGet();
            sleepQuietly(FIRESTORE_RTT_MS);
            return fields;
        });
        when(fieldRepo.findById(anyString())).thenAnswer(inv -> {
            dbReads.incrementAndGet();
            sleepQuietly(FIRESTORE_RTT_MS);
            String fid = inv.getArgument(0);
            return fields.stream().filter(f -> f.getFieldId().equals(fid)).findFirst();
        });

        FieldMonitoringRepository monRepo = mock(FieldMonitoringRepository.class);
        when(monRepo.page(anyString(), eq(farmId), anyString(), isNull(), anyInt(), anyMap(), isNull(), isNull()))
                .thenAnswer(inv -> {
                    dbReads.incrementAndGet();
                    sleepQuietly(FIRESTORE_RTT_MS);
                    String col = inv.getArgument(0);
                    String fid = inv.getArgument(2);
                    Instant now = Instant.now();
                    if ("soil_telemetry".equals(col)) {
                        return new CursorPage<>(List.of(Map.of(
                                "telemetryId", "t-" + fid, "farmId", farmId, "fieldId", fid,
                                "measurementType", "SOIL_MOISTURE", "rawValue", 48.0, "unit", "%",
                                "observedAt", now.toString(), "observedAtEpochMs", now.toEpochMilli(),
                                "validationStatus", "VALID", "source", "SENSOR")), null, false);
                    }
                    if ("ai_analysis_results".equals(col)) {
                        return new CursorPage<>(List.of(Map.of(
                                "analysisId", "a-" + fid, "farmId", farmId, "fieldId", fid,
                                "analysisType", "AGRICULTURAL_EVIDENCE_SUMMARY", "status", "COMPLETED",
                                "predictedFieldStatus", "Healthy", "predictedWaterNeed", "Low",
                                "createdAtEpochMs", now.toEpochMilli())), null, false);
                    }
                    return new CursorPage<>(List.of(Map.of(
                            "planId", "p-" + fid, "farmId", farmId, "fieldId", fid,
                            "status", "DRAFT", "recommendationStatus", "NO_IRRIGATION_NEEDED",
                            "createdAtEpochMs", now.toEpochMilli())), null, false);
                });

        AiInferenceClient aiClient = mock(AiInferenceClient.class);
        when(aiClient.availability()).thenAnswer(inv -> {
            aiCalls.incrementAndGet();
            sleepQuietly(AI_AVAIL_RTT_MS);
            return Map.of("available", true, "status", "AVAILABLE");
        });

        AgriculturalAnalysisService agriService = new AgriculturalAnalysisService(
                monRepo, auth, aiClient, java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor(), fieldRepo);
        DiseaseAnalysisService diseaseService = new DiseaseAnalysisService(
                monRepo, null, auth, aiClient, fieldRepo, null);
        SoilTelemetryService telemetryService = new SoilTelemetryService(
                monRepo, auth, fieldRepo, null, null);

        // Warmup
        agriService.getFieldIntelligence(farmId, fields.get(0).getFieldId(), uid);
        agriService.getLatestForFarm(farmId, uid);
        telemetryService.latestForFarm(farmId, uid);
        diseaseService.getLatestForFarm(farmId, uid);

        long[] intelSamples = new long[ITERATIONS];
        dbReads.set(0); aiCalls.set(0);
        for (int i = 0; i < ITERATIONS; i++) {
            long t0 = System.nanoTime();
            agriService.getFieldIntelligence(farmId, fields.get(0).getFieldId(), uid);
            intelSamples[i] = (System.nanoTime() - t0) / 1_000_000L;
        }
        String intelLine = stats("getFieldIntelligence", intelSamples, dbReads.get(), aiCalls.get());

        long[] latestAgriSamples = new long[ITERATIONS];
        dbReads.set(0); aiCalls.set(0);
        for (int i = 0; i < ITERATIONS; i++) {
            long t0 = System.nanoTime();
            agriService.getLatestForFarm(farmId, uid);
            latestAgriSamples[i] = (System.nanoTime() - t0) / 1_000_000L;
        }
        String latestAgriLine = stats("getLatestForFarm(agri,10f)", latestAgriSamples, dbReads.get(), aiCalls.get());

        long[] latestTelSamples = new long[ITERATIONS];
        dbReads.set(0); aiCalls.set(0);
        for (int i = 0; i < ITERATIONS; i++) {
            long t0 = System.nanoTime();
            telemetryService.latestForFarm(farmId, uid);
            latestTelSamples[i] = (System.nanoTime() - t0) / 1_000_000L;
        }
        String latestTelLine = stats("latestForFarm(tel,10f)", latestTelSamples, dbReads.get(), aiCalls.get());

        long[] latestDisSamples = new long[ITERATIONS];
        dbReads.set(0); aiCalls.set(0);
        for (int i = 0; i < ITERATIONS; i++) {
            long t0 = System.nanoTime();
            diseaseService.getLatestForFarm(farmId, uid);
            latestDisSamples[i] = (System.nanoTime() - t0) / 1_000_000L;
        }
        String latestDisLine = stats("getLatestForFarm(dis,10f)", latestDisSamples, dbReads.get(), aiCalls.get());

        // Concurrent burst: 8 simultaneous getFieldIntelligence calls
        int concurrent = 8;
        long[] burstSamples = new long[concurrent];
        dbReads.set(0); aiCalls.set(0);
        ExecutorService burstPool = Executors.newVirtualThreadPerTaskExecutor();
        CountDownLatch ready = new CountDownLatch(concurrent);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futs = new ArrayList<>();
        long burstT0 = System.nanoTime();
        for (int i = 0; i < concurrent; i++) {
            final int idx = i;
            futs.add(burstPool.submit(() -> {
                ready.countDown();
                try { start.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                long t0 = System.nanoTime();
                agriService.getFieldIntelligence(farmId, fields.get(idx % FIELD_COUNT).getFieldId(), uid);
                burstSamples[idx] = (System.nanoTime() - t0) / 1_000_000L;
            }));
        }
        ready.await();
        start.countDown();
        for (Future<?> f : futs) f.get();
        long burstWallMs = (System.nanoTime() - burstT0) / 1_000_000L;
        burstPool.shutdown();

        long usedHeapMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024);
        int threadCount = ManagementFactory.getThreadMXBean().getThreadCount();

        System.out.println("=== AGROAI CONTROLLED BENCHMARK ===");
        System.out.println("Config: FIRESTORE_RTT=" + FIRESTORE_RTT_MS + "ms, AI_AVAIL_RTT=" + AI_AVAIL_RTT_MS
                + "ms, FIELDS=" + FIELD_COUNT + ", ITERATIONS=" + ITERATIONS);
        System.out.println(intelLine);
        System.out.println(latestAgriLine);
        System.out.println(latestTelLine);
        System.out.println(latestDisLine);
        System.out.println(stats("burst8x_getFieldIntelligence", burstSamples, dbReads.get(), aiCalls.get())
                + " | wall=" + burstWallMs + "ms");
        System.out.println("JVM usedHeap=" + usedHeapMb + "MB | liveThreads=" + threadCount);
        System.out.println("===================================");
    }
}
