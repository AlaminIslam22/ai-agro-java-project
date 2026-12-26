package com.agroai.service;

import com.agroai.config.DataMode;
import com.agroai.exception.FieldNotFoundException;
import com.agroai.exception.UnauthorizedResourceAccessException;
import com.agroai.model.Field;
import com.agroai.model.FieldStatus;
import com.agroai.monitoring.MonitoringActivity;
import com.agroai.monitoring.MonitoringAuthorizationService;
import com.agroai.repository.CursorPage;
import com.agroai.repository.FieldMonitoringRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.util.ConcurrentIo;
import com.agroai.util.CursorPagination;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Evidence aggregation only; it does not produce disease classifications or unsupported agronomic claims. */
@Service
public class AgriculturalAnalysisService {
    private static final Logger log = LoggerFactory.getLogger(AgriculturalAnalysisService.class);

    private final FieldMonitoringRepository repository;
    private final MonitoringAuthorizationService authorization;
    private final AiInferenceClient aiClient;
    private final Executor executor;
    private final FieldRepository fieldRepository;
    private ConcurrentIo ioConcurrency;
    private DemoTelemetryService demoTelemetryService;
    private DataMode dataMode = DataMode.PRODUCTION;
    private final Set<String> automaticEvaluationsInFlight = ConcurrentHashMap.newKeySet();
    private static final long MAX_EVIDENCE_AGE_SECONDS = 24 * 60 * 60;
    private static final long AUTOMATIC_EVALUATION_COOLDOWN_SECONDS = 5 * 60;
    private static final Set<String> REQUIRED_FEATURES = Set.of("NITROGEN", "PHOSPHORUS", "POTASSIUM",
            "AIR_TEMPERATURE", "RELATIVE_HUMIDITY", "SOIL_PH", "RAINFALL", "SOIL_MOISTURE");
    /**
     * In TESTING mode, only these 5 supplementary indicators may be filled by DemoTelemetryService.
     * Physical sensor indicators (SOIL_MOISTURE / FC-28, AIR_TEMPERATURE / DHT11, RELATIVE_HUMIDITY / DHT11)
     * must NEVER receive demo replacements.
     */
    private static final Set<String> SUPPLEMENTARY_DEMO_FEATURES = Set.of(
            "NITROGEN", "PHOSPHORUS", "POTASSIUM", "SOIL_PH", "RAINFALL");

    public AgriculturalAnalysisService(FieldMonitoringRepository repository,
                                       MonitoringAuthorizationService authorization,
                                       AiInferenceClient aiClient) {
        this(repository, authorization, aiClient, java.util.concurrent.ForkJoinPool.commonPool(), null);
    }

    public AgriculturalAnalysisService(FieldMonitoringRepository repository,
                                       MonitoringAuthorizationService authorization,
                                       AiInferenceClient aiClient,
                                       Executor executor) {
        this(repository, authorization, aiClient, executor, null);
    }

    @Autowired
    public AgriculturalAnalysisService(FieldMonitoringRepository repository,
                                       MonitoringAuthorizationService authorization,
                                       AiInferenceClient aiClient,
                                       @org.springframework.beans.factory.annotation.Qualifier("analysisTaskExecutor") Executor executor,
                                       @Autowired(required = false) FieldRepository fieldRepository) {
        this.repository = repository;
        this.authorization = authorization;
        this.aiClient = aiClient;
        this.executor = executor != null ? executor : java.util.concurrent.ForkJoinPool.commonPool();
        this.fieldRepository = fieldRepository;
    }

    @Autowired(required = false)
    public void setIoConcurrency(@org.springframework.beans.factory.annotation.Qualifier("ioConcurrency") ConcurrentIo ioConcurrency) {
        this.ioConcurrency = ioConcurrency;
    }

    @Autowired(required = false)
    public void setDemoTelemetryService(DemoTelemetryService demoTelemetryService) {
        this.demoTelemetryService = demoTelemetryService;
    }

    @Autowired(required = false)
    public void setDataMode(@org.springframework.beans.factory.annotation.Value("${agroai.data-mode:PRODUCTION}") String rawMode) {
        this.dataMode = DataMode.fromProperty(rawMode);
    }

    public void setDataMode(DataMode dataMode) {
        this.dataMode = dataMode != null ? dataMode : DataMode.PRODUCTION;
    }

    public DataMode getDataMode() {
        return dataMode;
    }

    private <T> List<T> runParallelIo(List<java.util.function.Supplier<T>> tasks) {
        if (ioConcurrency != null) {
            return ioConcurrency.runAll(tasks);
        }
        try (ConcurrentIo local = new ConcurrentIo()) {
            return local.runAll(tasks);
        }
    }

    public Map<String, Object> create(String farmId, String fieldId, String uid) {
        return create(farmId, fieldId, uid, false);
    }

    public Map<String, Object> create(String farmId, String fieldId, String uid, boolean async) {
        return createInternal(farmId, fieldId, uid, async, "analysis_" + UUID.randomUUID(), false);
    }

    /** Called only after an existing authorized human or registered-device telemetry write succeeds. */
    public void triggerAutomaticEvaluation(String farmId, String fieldId, String actorUid) {
        if (fieldRepository == null || farmId == null || fieldId == null || actorUid == null) return;
        String analysisId = null;
        try {
            CursorPage<Map<String, Object>> page = repository.page("soil_telemetry", farmId, fieldId, null,
                    CursorPagination.MAX_PAGE_SIZE, Map.of(), null, null);
            Instant cutoff = Instant.now().minusSeconds(MAX_EVIDENCE_AGE_SECONDS);
            Map<String, Map<String, Object>> latestByFeature = new LinkedHashMap<>();
            for (Map<String, Object> item : page.items()) {
                if (!farmId.equals(item.get("farmId")) || !fieldId.equals(item.get("fieldId"))
                        || !REQUIRED_FEATURES.contains(String.valueOf(item.get("measurementType")))
                        || !isEligibleEvidence(item, farmId, fieldId, cutoff)) continue;
                String type = String.valueOf(item.get("measurementType"));
                Map<String, Object> prior = latestByFeature.get(type);
                if (prior == null || observedAt(item).isAfter(observedAt(prior))) latestByFeature.put(type, item);
            }
            if (latestByFeature.isEmpty()) return;
            List<String> missingFeatures = REQUIRED_FEATURES.stream()
                    .filter(type -> !latestByFeature.containsKey(type)).sorted().toList();
            List<String> references = latestByFeature.values().stream()
                    .map(item -> String.valueOf(item.get("telemetryId"))).sorted().toList();
            String signature = farmId + "|" + fieldId + "|" + String.join("|", references)
                    + "|missing=" + String.join(",", missingFeatures);
            analysisId = "analysis_auto_" + UUID.nameUUIDFromBytes(signature.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String fieldKey = farmId + "|" + fieldId;
            if (!automaticEvaluationsInFlight.add(fieldKey)) return;
            var existing = repository.find("ai_analysis_results", analysisId);
            if (existing.isPresent()) {
                Map<String, Object> record = existing.get();
                if (isRetryableAutomaticRecord(record)) {
                    retryAutomaticEvaluation(farmId, fieldId, actorUid, analysisId, fieldKey, record);
                    return;
                }
                automaticEvaluationsInFlight.remove(fieldKey);
                return;
            }
            CursorPage<Map<String, Object>> recent = repository.page("ai_analysis_results", farmId, fieldId, null,
                    20, Map.of("evaluationTrigger", "AUTOMATIC_REAL_TELEMETRY"), null, null);
            Instant cooldownCutoff = Instant.now().minusSeconds(AUTOMATIC_EVALUATION_COOLDOWN_SECONDS);
            boolean recentlyEvaluated = recent.items().stream().anyMatch(item -> item.get("createdAt") != null
                    && item.get("missingMeasurements") instanceof List<?> missing && missing.isEmpty()
                    && Instant.parse(String.valueOf(item.get("createdAt"))).isAfter(cooldownCutoff));
            if (recentlyEvaluated) {
                automaticEvaluationsInFlight.remove(fieldKey);
                return;
            }
            if (missingFeatures.isEmpty()) {
                createInternal(farmId, fieldId, actorUid, true, analysisId, true, fieldKey);
            } else {
                createInsufficientAutomaticRecord(farmId, fieldId, actorUid, analysisId,
                        fieldKey, latestByFeature, missingFeatures);
            }
        } catch (Exception failure) {
            if (farmId != null && fieldId != null) automaticEvaluationsInFlight.remove(farmId + "|" + fieldId);
            log.warn("Automatic agricultural evaluation could not be queued for field {}: {}", fieldId, failure.getMessage());
        }
    }

    private void createInsufficientAutomaticRecord(String farmId, String fieldId, String actorUid,
                                                   String analysisId, String fieldKey,
                                                   Map<String, Map<String, Object>> latestByFeature,
                                                   List<String> missingFeatures) {
        try {
            Field field = fieldRepository.findById(fieldId).orElse(null);
            if (field == null || !farmId.equals(field.getFarmId())) return;
            Instant now = Instant.now();
            List<Map<String, Object>> evidence = latestByFeature.values().stream()
                    .sorted(java.util.Comparator.comparing(item -> String.valueOf(item.get("measurementType"))))
                    .map(AgriculturalAnalysisService::measurementEvidence).toList();
            List<String> references = latestByFeature.values().stream()
                    .map(item -> String.valueOf(item.get("telemetryId"))).sorted().toList();
            Map<String, Object> record = new LinkedHashMap<>();
            record.put("analysisId", analysisId);
            record.put("id", analysisId);
            record.put("analysisType", "AGRICULTURAL_EVIDENCE_SUMMARY");
            record.put("evaluationTrigger", "AUTOMATIC_REAL_TELEMETRY");
            record.put("farmId", farmId);
            record.put("fieldId", fieldId);
            record.put("initiatedByUid", actorUid);
            record.put("automaticRetryCount", 1);
            record.put("status", "INSUFFICIENT_DATA");
            record.put("tabularStatus", "INSUFFICIENT_DATA");
            record.put("missingMeasurements", missingFeatures);
            record.put("cropType", field.getCropType() == null ? null : field.getCropType().name());
            record.put("fieldAreaHectares", field.getAreaHectares());
            record.put("telemetryRecordCount", evidence.size());
            record.put("telemetryReferences", references);
            record.put("measurements", evidence);
            record.put("riskIndicators", List.of());
            record.put("recommendations", List.of());
            record.put("ruleVersion", "evidence-summary-v1");
            record.put("explanation", "No tabular inference was run because required real measurements are missing.");
            record.put("limitations", List.of("No predictions are produced until all eight required real measurements are available."));
            record.put("createdAt", now.toString());
            record.put("createdAtEpochMs", now.toEpochMilli());
            record.put("updatedAt", now.toString());
            record.put("updatedAtEpochMs", now.toEpochMilli());
            repository.createWithActivity("ai_analysis_results", analysisId, record,
                    MonitoringActivity.create(farmId, fieldId, actorUid, "AGRICULTURAL_ANALYSIS_INSUFFICIENT_DATA",
                            "ANALYSIS", analysisId, "Automatic evaluation is waiting for required real field measurements"));
        } finally {
            automaticEvaluationsInFlight.remove(fieldKey);
        }
    }

    private static Map<String, Object> measurementEvidence(Map<String, Object> item) {
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("measurementType", item.get("measurementType"));
        evidence.put("value", item.get("rawValue"));
        evidence.put("unit", item.get("unit"));
        evidence.put("observedAt", item.get("observedAt"));
        evidence.put("validationStatus", item.get("validationStatus"));
        evidence.put("telemetryId", item.get("telemetryId"));
        evidence.put("source", item.get("source"));
        evidence.put("sensorId", item.get("sensorId"));
        return evidence;
    }

    private static Instant observedAt(Map<String, Object> item) {
        return Instant.parse(String.valueOf(item.get("observedAt")));
    }

    private boolean isRetryableAutomaticRecord(Map<String, Object> record) {
        int attempts = record.get("automaticRetryCount") instanceof Number count ? count.intValue() : 1;
        if (attempts >= 3) return false;
        String status = String.valueOf(record.get("status"));
        String tabularStatus = String.valueOf(record.get("tabularStatus"));
        boolean failed = "FAILED".equals(status) || "FAILED".equals(tabularStatus);
        boolean interrupted = "PENDING".equals(status) || "PROCESSING".equals(status)
                || "PENDING".equals(tabularStatus) || "PROCESSING".equals(tabularStatus);
        if (!failed && !interrupted) return false;
        Object lastUpdate = record.getOrDefault("updatedAt", record.get("createdAt"));
        try {
            return Instant.parse(String.valueOf(lastUpdate))
                    .isBefore(Instant.now().minusSeconds(AUTOMATIC_EVALUATION_COOLDOWN_SECONDS));
        } catch (RuntimeException missingTimestamp) {
            return true;
        }
    }

    private void retryAutomaticEvaluation(String farmId, String fieldId, String actorUid, String analysisId,
                                          String inFlightKey, Map<String, Object> record) {
        Field field = fieldRepository.findById(fieldId).orElse(null);
        if (field == null || !farmId.equals(field.getFarmId())) {
            automaticEvaluationsInFlight.remove(inFlightKey);
            return;
        }
        record.put("automaticRetryCount", (record.get("automaticRetryCount") instanceof Number count ? count.intValue() : 1) + 1);
        record.put("status", "PENDING");
        record.put("tabularStatus", "PENDING");
        record.remove("errorMessage");
        record.remove("tabularErrorMessage");
        record.put("updatedAt", Instant.now().toString());
        record.put("updatedAtEpochMs", Instant.now().toEpochMilli());
        repository.updateWithActivity("ai_analysis_results", analysisId, record,
                MonitoringActivity.create(farmId, fieldId, actorUid, "AGRICULTURAL_ANALYSIS_RETRY_QUEUED", "ANALYSIS", analysisId,
                        "Automatic agricultural evaluation retry queued"));
        Map<String, Object> retryCopy = new LinkedHashMap<>(record);
        CompletableFuture.runAsync(() -> {
            try { executeInferenceLifecycle(analysisId, farmId, fieldId, field, actorUid, retryCopy); }
            finally { automaticEvaluationsInFlight.remove(inFlightKey); }
        }, executor);
    }

    private Map<String, Object> createInternal(String farmId, String fieldId, String uid, boolean async,
                                               String id, boolean trustedTelemetryCaller) {
        return createInternal(farmId, fieldId, uid, async, id, trustedTelemetryCaller, null);
    }

    private Map<String, Object> createInternal(String farmId, String fieldId, String uid, boolean async,
                                               String id, boolean trustedTelemetryCaller, String inFlightKey) {
        Field field = trustedTelemetryCaller
                ? fieldRepository.findById(fieldId).orElse(null)
                : authorization.requireWriteAccess(farmId, fieldId, uid);
        if (trustedTelemetryCaller && (field == null || !farmId.equals(field.getFarmId()))) {
            throw new FieldNotFoundException(fieldId);
        }
        String resolvedFieldId = field != null && field.getFieldId() != null ? field.getFieldId() : fieldId;

        Instant now = Instant.now();

        Map<String, Object> record = new LinkedHashMap<>();
        record.put("analysisId", id);
        record.put("id", id);
        record.put("analysisType", "AGRICULTURAL_EVIDENCE_SUMMARY");
        if (trustedTelemetryCaller) record.put("evaluationTrigger", "AUTOMATIC_REAL_TELEMETRY");
        if (trustedTelemetryCaller) record.put("automaticRetryCount", 1);
        if (trustedTelemetryCaller) record.put("missingMeasurements", List.of());
        record.put("farmId", farmId);
        record.put("fieldId", resolvedFieldId);
        record.put("initiatedByUid", uid);
        record.put("status", "PENDING");
        record.put("cropType", field != null && field.getCropType() != null ? field.getCropType().name() : null);
        record.put("fieldAreaHectares", field != null ? field.getAreaHectares() : null);
        record.put("telemetryRecordCount", 0);
        record.put("telemetryReferences", List.of());
        record.put("measurements", List.of());
        record.put("riskIndicators", List.of());
        record.put("recommendations", List.of());
        resolveDiseaseEngineState(farmId, resolvedFieldId, record);
        record.put("tabularStatus", "PENDING");
        record.put("ruleVersion", "evidence-summary-v1");
        record.put("explanation", "This record summarizes stored field and soil measurements with tabular ML inference when complete readings are present.");
        record.put("limitations", buildLimitations(String.valueOf(record.get("diseaseDetectionStatus")), false));
        record.put("createdAt", now.toString());
        record.put("createdAtEpochMs", now.toEpochMilli());

        repository.createWithActivity("ai_analysis_results", id, record,
                MonitoringActivity.create(farmId, resolvedFieldId, uid, "AGRICULTURAL_ANALYSIS_REQUESTED", "ANALYSIS", id,
                        "Agricultural evidence summary requested"));

        if (async) {
            Map<String, Object> asyncCopy = new LinkedHashMap<>(record);
            CompletableFuture.runAsync(() -> {
                try { executeInferenceLifecycle(id, farmId, resolvedFieldId, field, uid, asyncCopy); }
                finally { if (inFlightKey != null) automaticEvaluationsInFlight.remove(inFlightKey); }
            }, executor);
            return new LinkedHashMap<>(record);
        } else {
            executeInferenceLifecycle(id, farmId, resolvedFieldId, field, uid, record);
            return record;
        }
    }

    private void executeInferenceLifecycle(String analysisId, String farmId, String resolvedFieldId, Field field, String uid, Map<String, Object> record) {
        try {
            record.put("status", "PROCESSING");
            record.put("tabularStatus", "PROCESSING");
            record.put("updatedAt", Instant.now().toString());
            record.put("updatedAtEpochMs", Instant.now().toEpochMilli());
            repository.updateWithActivity("ai_analysis_results", analysisId, record,
                    MonitoringActivity.create(farmId, resolvedFieldId, uid, "AGRICULTURAL_ANALYSIS_PROCESSING", "ANALYSIS", analysisId,
                            "Agricultural evidence summary processing started"));

            CursorPage<Map<String, Object>> telemetry = repository.page("soil_telemetry", farmId, resolvedFieldId, null,
                    CursorPagination.MAX_PAGE_SIZE, Map.of(), null, null);
            List<Map<String, Object>> allEvidence = telemetry.items();
            Instant evidenceCutoff = Instant.now().minusSeconds(MAX_EVIDENCE_AGE_SECONDS);
            List<Map<String, Object>> evidence = allEvidence.stream()
                    .filter(item -> isEligibleEvidence(item, farmId, resolvedFieldId, evidenceCutoff))
                    .sorted(java.util.Comparator.comparing(AgriculturalAnalysisService::observedAt).reversed())
                    .toList();
            List<String> risks = allEvidence.stream().filter(item -> "OUT_OF_RANGE".equals(item.get("validationStatus")))
                    .map(item -> "Out-of-range " + item.get("measurementType") + " reading: " + item.get("telemetryId"))
                    .toList();

            Set<String> availableFeatures = new java.util.LinkedHashSet<>(evidence.stream()
                    .map(item -> String.valueOf(item.get("measurementType")))
                    .filter(REQUIRED_FEATURES::contains).collect(java.util.stream.Collectors.toSet()));

            // Track real measurements first — never overwrite physical FC-28 / DHT11 / MANUAL readings.
            Double nVal = null, pVal = null, kVal = null, tempVal = null, humVal = null, phVal = null, rainVal = null, moistureVal = null;
            Map<String, String> inputSources = new LinkedHashMap<>();
            List<Map<String, Object>> normalizedMeasurements = new ArrayList<>();
            for (Map<String, Object> item : evidence) {
                String type = String.valueOf(item.get("measurementType"));
                Object raw = item.get("rawValue");
                if (raw instanceof Number num) {
                    double val = num.doubleValue();
                    String resolvedSrc = resolveInputSourceLabel(item);
                    boolean assigned = false;
                    switch (type) {
                        case "NITROGEN" -> { if (nVal == null) { nVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "PHOSPHORUS" -> { if (pVal == null) { pVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "POTASSIUM" -> { if (kVal == null) { kVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "AIR_TEMPERATURE", "SOIL_TEMPERATURE" -> { if (tempVal == null) { tempVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "RELATIVE_HUMIDITY" -> { if (humVal == null) { humVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "SOIL_PH" -> { if (phVal == null) { phVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "RAINFALL" -> { if (rainVal == null) { rainVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                        case "SOIL_MOISTURE" -> { if (moistureVal == null) { moistureVal = val; inputSources.put(type, resolvedSrc); assigned = true; } }
                    }
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("measurementType", type);
                    entry.put("value", raw);
                    entry.put("unit", item.get("unit"));
                    entry.put("observedAt", item.get("observedAt"));
                    entry.put("validationStatus", item.get("validationStatus"));
                    entry.put("source", resolvedSrc);
                    entry.put("isDemo", false);
                    normalizedMeasurements.add(entry);
                    if (assigned) availableFeatures.add(type);
                }
            }

            // In TESTING MODE only, fill missing AI input features from existing DemoTelemetryService.
            // Demo inputs are NEVER written to Firestore soil_telemetry and NEVER replace real sensor values.
            boolean usedDemoInputs = false;
            if (dataMode.isTesting() && demoTelemetryService != null && !availableFeatures.containsAll(REQUIRED_FEATURES)) {
                try {
                    Map<String, Object> demoSnapshot = demoTelemetryService.snapshot(farmId, resolvedFieldId, uid);
                    if (demoSnapshot != null && demoSnapshot.get("measurements") instanceof List<?> demoList) {
                        String generatedAt = demoSnapshot.get("generatedAtEpochMs") instanceof Number ms
                                ? Instant.ofEpochMilli(ms.longValue()).toString() : Instant.now().toString();
                        for (Object obj : demoList) {
                            if (!(obj instanceof Map<?, ?> dm)) continue;
                            String demoType = mapDemoMeasurementType(String.valueOf(dm.get("measurementType")));
                            if (demoType == null || availableFeatures.contains(demoType)) continue;
                            if (!(dm.get("value") instanceof Number num) || !Double.isFinite(num.doubleValue())) continue;
                            double val = num.doubleValue();
                            switch (demoType) {
                                case "NITROGEN" -> nVal = val;
                                case "PHOSPHORUS" -> pVal = val;
                                case "POTASSIUM" -> kVal = val;
                                case "AIR_TEMPERATURE" -> tempVal = val;
                                case "RELATIVE_HUMIDITY" -> humVal = val;
                                case "SOIL_PH" -> phVal = val;
                                case "RAINFALL" -> rainVal = val;
                                default -> { continue; }
                            }
                            availableFeatures.add(demoType);
                            inputSources.put(demoType, "DEMO_PROVIDER");
                            usedDemoInputs = true;
                            Map<String, Object> demoEntry = new LinkedHashMap<>();
                            demoEntry.put("measurementType", demoType);
                            demoEntry.put("value", val);
                            demoEntry.put("unit", dm.get("unit"));
                            demoEntry.put("observedAt", generatedAt);
                            demoEntry.put("validationStatus", "VALID");
                            demoEntry.put("source", "DEMO_PROVIDER");
                            demoEntry.put("isDemo", true);
                            demoEntry.put("aiEligible", true);
                            normalizedMeasurements.add(demoEntry);
                        }
                    }
                } catch (Exception demoErr) {
                    log.warn("Could not load demo inputs in TESTING mode for field {}: {}", resolvedFieldId, demoErr.getMessage());
                }
            }

            List<String> missingFeatures = REQUIRED_FEATURES.stream().filter(type -> !availableFeatures.contains(type)).sorted().toList();
            record.put("dataMode", dataMode.name());
            record.put("hasDemoInputs", usedDemoInputs);
            record.put("inputSources", inputSources);
            record.put("status", missingFeatures.isEmpty() ? "COMPLETED" : "INSUFFICIENT_DATA");
            record.put("missingMeasurements", missingFeatures);
            record.put("telemetryRecordCount", evidence.size());
            record.put("telemetryReferences", evidence.stream().map(item -> item.get("telemetryId")).toList());
            record.put("measurements", normalizedMeasurements);
            record.put("riskIndicators", risks);

            if (nVal != null && pVal != null && kVal != null && tempVal != null &&
                humVal != null && phVal != null && rainVal != null && moistureVal != null && aiClient != null) {
                try {
                    Map<String, Object> featMap = new LinkedHashMap<>();
                    featMap.put("n", nVal);
                    featMap.put("p", pVal);
                    featMap.put("k", kVal);
                    featMap.put("temperature", tempVal);
                    featMap.put("humidity", humVal);
                    featMap.put("ph", phVal);
                    featMap.put("rainfall", rainVal);
                    featMap.put("soil_moisture", moistureVal);
                    if (dataMode.isTesting()) {
                        featMap.put("data_mode", dataMode.name());
                    }
                    Map<String, Object> aiResult = aiClient.inferTabular(featMap);
                    record.put("tabularStatus", "COMPLETED");
                    record.put("predictedWaterNeed", aiResult.get("water_need"));
                    record.put("predictedFieldStatus", aiResult.get("field_status"));
                    record.put("waterNeedConfidence", aiResult.get("water_need_confidence"));
                    record.put("fieldStatusConfidence", aiResult.get("field_status_confidence"));
                    record.put("recommendedCrop", aiResult.get("recommended_crop"));
                    record.put("cropConfidence", aiResult.get("crop_confidence"));
                    record.put("tabularModelVersion", aiResult.get("model_version"));
                    record.put("labelProvenance", usedDemoInputs ? "hybrid_testing_rule_derived" : "rule_derived");
                    record.put("labelMethod", "agronomic_rule_v1");
                    record.put("tabularDisclaimer", aiResult.get("disclaimer"));
                } catch (Exception e) {
                    log.warn("Tabular AI inference failed for analysis {}: {}", analysisId, e.getMessage());
                    record.put("tabularStatus", "FAILED");
                    record.put("tabularErrorMessage", e.getMessage());
                }
            } else {
                record.put("tabularStatus", availableFeatures.containsAll(REQUIRED_FEATURES)
                        ? "MODEL_UNAVAILABLE" : "INSUFFICIENT_DATA");
            }

            resolveDiseaseEngineState(farmId, resolvedFieldId, record);
            record.put("limitations", buildLimitations(String.valueOf(record.get("diseaseDetectionStatus")), evidence.isEmpty()));
            record.put("updatedAt", Instant.now().toString());
            record.put("updatedAtEpochMs", Instant.now().toEpochMilli());

            repository.updateWithActivity("ai_analysis_results", analysisId, record,
                    MonitoringActivity.create(farmId, resolvedFieldId, uid, "AGRICULTURAL_ANALYSIS_" + record.get("status"), "ANALYSIS", analysisId,
                            "Agricultural evidence summary completed (" + record.get("status") + ")"));
        } catch (Exception e) {
            log.error("Failed to execute agricultural analysis lifecycle for {}", analysisId, e);
            record.put("status", "FAILED");
            record.put("tabularStatus", "FAILED");
            record.put("errorMessage", e.getMessage());
            record.put("updatedAt", Instant.now().toString());
            record.put("updatedAtEpochMs", Instant.now().toEpochMilli());
            try {
                repository.updateWithActivity("ai_analysis_results", analysisId, record,
                        MonitoringActivity.create(farmId, resolvedFieldId, uid, "AGRICULTURAL_ANALYSIS_FAILED", "ANALYSIS", analysisId,
                                "Agricultural analysis failed"));
            } catch (Exception ex) {
                log.error("Failed to persist failed analysis state", ex);
            }
        }
    }

    private static boolean isEligibleEvidence(Map<String, Object> item, String farmId, String fieldId, Instant cutoff) {
        if (!"VALID".equals(item.get("validationStatus")) || !isRealTelemetrySource(item)) return false;
        if (item.get("farmId") != null && !farmId.equals(item.get("farmId"))) return false;
        if (item.get("fieldId") != null && !fieldId.equals(item.get("fieldId"))) return false;
        if (!(item.get("rawValue") instanceof Number number) || !Double.isFinite(number.doubleValue())) return false;
        try {
            Instant observedAt = Instant.parse(String.valueOf(item.get("observedAt")));
            return !observedAt.isBefore(cutoff) && !observedAt.isAfter(Instant.now().plusSeconds(300));
        } catch (RuntimeException invalidTimestamp) {
            return false;
        }
    }

    private static boolean isRealTelemetrySource(Map<String, Object> item) {
        String source = String.valueOf(item.getOrDefault("source", "")).trim().toUpperCase();
        return Set.of("MANUAL", "SENSOR").contains(source);
    }

    private static String resolveInputSourceLabel(Map<String, Object> item) {
        String source = String.valueOf(item.getOrDefault("source", "")).trim().toUpperCase();
        String sensorId = String.valueOf(item.getOrDefault("sensorId", "")).toUpperCase();
        if ("SENSOR".equals(source)) {
            if (sensorId.contains("FC-28") || sensorId.contains("FC28")) return "FC28_SENSOR";
            if (sensorId.contains("DHT11")) return "DHT11_SENSOR";
            return "SENSOR";
        }
        return source.isBlank() ? "UNKNOWN" : source;
    }

    private static String mapDemoMeasurementType(String demoType) {
        if (demoType == null) return null;
        String mapped = switch (demoType.trim().toUpperCase()) {
            case "PH" -> "SOIL_PH";
            case "NITROGEN", "PHOSPHORUS", "POTASSIUM", "RAINFALL" -> demoType.trim().toUpperCase();
            default -> null;
        };
        return (mapped != null && SUPPLEMENTARY_DEMO_FEATURES.contains(mapped)) ? mapped : null;
    }

    private void resolveDiseaseEngineState(String farmId, String fieldId, Map<String, Object> record) {
        String status = "MODEL_UNAVAILABLE";
        Object predictedDisease = null;
        Object confidenceScore = null;
        try {
            CursorPage<Map<String, Object>> page = repository.page(
                    "ai_analysis_results", farmId, fieldId, null, 10,
                    Map.of("analysisType", DiseaseAnalysisService.ANALYSIS_TYPE), null, null);
            if (page != null && page.items() != null) {
                for (Map<String, Object> item : page.items()) {
                    if (farmId.equals(item.get("farmId")) && fieldId.equals(item.get("fieldId"))
                            && "COMPLETED".equals(item.get("status")) && item.get("predictedClass") != null) {
                        status = "COMPLETED";
                        predictedDisease = item.get("predictedClass");
                        confidenceScore = item.get("confidenceScore");
                        record.put("latestDiseaseAnalysisId", item.get("analysisId"));
                        record.put("diseaseConfidence", item.get("confidence"));
                        record.put("isHealthy", item.get("isHealthy"));
                        break;
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Could not inspect latest disease analysis for field {}: {}", fieldId, e.getMessage());
        }

        if ("MODEL_UNAVAILABLE".equals(status) && aiClient != null) {
            try {
                Map<String, Object> avail = aiClient.availability();
                if (avail != null && Boolean.TRUE.equals(avail.get("available"))) {
                    status = "AVAILABLE";
                }
            } catch (Exception e) {
                log.debug("AI disease availability check failed: {}", e.getMessage());
            }
        }

        record.put("diseaseDetectionStatus", status);
        record.put("predictedDisease", predictedDisease);
        record.put("confidenceScore", confidenceScore);
    }

    private static List<String> buildLimitations(String diseaseStatus, boolean noTelemetry) {
        List<String> list = new ArrayList<>();
        if ("AVAILABLE".equals(diseaseStatus)) {
            list.add("Disease detection TFLite engine is ready; upload a leaf image for image-based disease inference.");
        } else if ("COMPLETED".equals(diseaseStatus)) {
            list.add("Latest leaf disease prediction is linked from persisted TFLite image analysis.");
        } else {
            list.add("Disease detection is unavailable until the trained TFLite model is online.");
        }
        list.add("Tabular Water Need and Field Status are predicted using models trained on rule-derived agronomic labels (label_method=agronomic_rule_v1).");
        if (noTelemetry) {
            list.add("No telemetry records were available at analysis time.");
        } else {
            list.add("This summary does not infer unmeasured soil conditions.");
        }
        return list;
    }

    public Map<String, Object> get(String farmId, String fieldId, String analysisId, String uid) {
        Field authorizedField = authorization.requireReadAccess(farmId, fieldId, uid);
        String resolvedFieldId = authorizedField != null && authorizedField.getFieldId() != null ? authorizedField.getFieldId() : fieldId;
        Map<String, Object> result = repository.find("ai_analysis_results", analysisId)
                .orElseThrow(() -> new FieldNotFoundException(analysisId));
        if (!farmId.equals(result.get("farmId")) || !resolvedFieldId.equals(result.get("fieldId"))) {
            throw new FieldNotFoundException(analysisId);
        }
        return result;
    }

    public CursorPage<Map<String, Object>> list(String farmId, String fieldId, String uid, String cursor, Integer size) {
        Field authorizedField = authorization.requireReadAccess(farmId, fieldId, uid);
        String resolvedFieldId = authorizedField != null && authorizedField.getFieldId() != null ? authorizedField.getFieldId() : fieldId;
        int pageSize = CursorPagination.validatePageSize(size);
        CursorPage<Map<String, Object>> raw = repository.page("ai_analysis_results", farmId, resolvedFieldId, CursorPagination.decode(cursor),
                pageSize, Map.of("analysisType", "AGRICULTURAL_EVIDENCE_SUMMARY"), null, null);
        List<Map<String, Object>> agriOnly = raw.items().stream()
                .filter(item -> farmId.equals(item.get("farmId")) && resolvedFieldId.equals(item.get("fieldId")))
                .filter(item -> !DiseaseAnalysisService.ANALYSIS_TYPE.equals(item.get("analysisType")))
                .toList();
        return new CursorPage<>(agriOnly, raw.nextCursor(), raw.hasNext());
    }

    public Map<String, Object> getFieldIntelligence(String farmId, String fieldId, String uid) {
        Field authorizedField = authorization.requireReadAccess(farmId, fieldId, uid);
        String resolvedFieldId = authorizedField != null && authorizedField.getFieldId() != null
                ? authorizedField.getFieldId()
                : fieldId;

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("farmId", farmId);
        summary.put("fieldId", resolvedFieldId);
        summary.put("fieldName", authorizedField != null ? authorizedField.getName() : null);
        summary.put("cropType", authorizedField != null && authorizedField.getCropType() != null
                ? authorizedField.getCropType().name() : null);
        summary.put("generatedAt", Instant.now().toString());

        // Fan out the 4 independent read calls concurrently AFTER authorization succeeds.
        @SuppressWarnings("unchecked")
        List<Object> parallelResults = runParallelIo(List.of(
                () -> repository.page("ai_analysis_results", farmId, resolvedFieldId, null, 20, Map.of(), null, null),
                () -> repository.page("soil_telemetry", farmId, resolvedFieldId, null, 25, Map.of(), null, null),
                () -> {
                    Map<String, Object> fallback = Map.of("available", false, "status", "MODEL_UNAVAILABLE");
                    if (aiClient == null) return fallback;
                    try {
                        Map<String, Object> availResp = aiClient.availability();
                        return availResp != null ? availResp : fallback;
                    } catch (Exception ignored) {
                        // Fail-closed availability
                        return fallback;
                    }
                },
                () -> repository.page("irrigation_plans", farmId, resolvedFieldId, null, 1, Map.of(), null, null)
        ));

        @SuppressWarnings("unchecked")
        CursorPage<Map<String, Object>> page = (CursorPage<Map<String, Object>>) parallelResults.get(0);
        Map<String, Object> latestTabular = null;
        Map<String, Object> latestDisease = null;
        if (page != null && page.items() != null) {
            for (Map<String, Object> item : page.items()) {
                if (!farmId.equals(item.get("farmId")) || !resolvedFieldId.equals(item.get("fieldId"))) {
                    continue;
                }
                Object type = item.get("analysisType");
                if (DiseaseAnalysisService.ANALYSIS_TYPE.equals(type)) {
                    if (latestDisease == null) latestDisease = item;
                } else if (latestTabular == null) {
                    latestTabular = item;
                }
            }
        }
        summary.put("latestAgriculturalAnalysis", latestTabular);
        summary.put("latestDiseaseAnalysis", latestDisease);
        summary.put("advisory", latestDisease != null && latestDisease.get("researchReport") instanceof Map<?, ?> rr
                ? rr.get("advisory")
                : null);

        Map<String, Object> latestTelemetryByType = new LinkedHashMap<>();
        long staleCutoffMs = Instant.now().minusSeconds(24 * 60 * 60).toEpochMilli();
        boolean anyStaleTelemetry = false;
        @SuppressWarnings("unchecked")
        CursorPage<Map<String, Object>> telPage = (CursorPage<Map<String, Object>>) parallelResults.get(1);
        if (telPage != null && telPage.items() != null) {
            for (Map<String, Object> t : telPage.items()) {
                String mType = String.valueOf(t.getOrDefault("measurementType", ""));
                if (mType.isBlank() || latestTelemetryByType.containsKey(mType)) continue;
                Map<String, Object> entry = new LinkedHashMap<>(t);
                long obsMs = t.get("observedAtEpochMs") instanceof Number n ? n.longValue() : 0L;
                boolean isStale = obsMs > 0 && obsMs < staleCutoffMs;
                if (isStale) anyStaleTelemetry = true;
                entry.put("isStale", isStale);
                latestTelemetryByType.put(mType, entry);
            }
        }
        summary.put("latestTelemetry", latestTelemetryByType);
        summary.put("dataMode", dataMode.name());
        boolean intelligenceUsedDemo = false;
        if (dataMode.isTesting() && demoTelemetryService != null) {
            try {
                Map<String, Object> demoSnapshot = demoTelemetryService.snapshot(farmId, resolvedFieldId, uid);
                if (demoSnapshot != null && demoSnapshot.get("measurements") instanceof List<?> demoList) {
                    String generatedAt = demoSnapshot.get("generatedAtEpochMs") instanceof Number ms
                            ? Instant.ofEpochMilli(ms.longValue()).toString() : Instant.now().toString();
                    for (Object obj : demoList) {
                        if (!(obj instanceof Map<?, ?> dm)) continue;
                        String mapped = mapDemoMeasurementType(String.valueOf(dm.get("measurementType")));
                        if (mapped == null || latestTelemetryByType.containsKey(mapped)) continue;
                        if (!(dm.get("value") instanceof Number num) || !Double.isFinite(num.doubleValue())) continue;
                        Map<String, Object> entry = new LinkedHashMap<>();
                        entry.put("measurementType", mapped);
                        entry.put("rawValue", num.doubleValue());
                        entry.put("value", num.doubleValue());
                        entry.put("unit", dm.get("unit"));
                        entry.put("observedAt", generatedAt);
                        entry.put("validationStatus", "VALID");
                        entry.put("source", "DEMO_PROVIDER");
                        entry.put("isDemo", true);
                        entry.put("isStale", false);
                        latestTelemetryByType.put(mapped, entry);
                        intelligenceUsedDemo = true;
                    }
                }
            } catch (Exception demoErr) {
                log.debug("Could not append testing demo telemetry for intelligence view {}: {}", resolvedFieldId, demoErr.getMessage());
            }
        }
        summary.put("hasDemoInputs", intelligenceUsedDemo);
        summary.put("hasStaleTelemetry", anyStaleTelemetry);

        @SuppressWarnings("unchecked")
        Map<String, Object> diseaseAvail = (Map<String, Object>) parallelResults.get(2);
        summary.put("diseaseAvailability", diseaseAvail);

        @SuppressWarnings("unchecked")
        CursorPage<Map<String, Object>> irrPage = (CursorPage<Map<String, Object>>) parallelResults.get(3);
        Map<String, Object> latestIrrigation = irrPage != null && irrPage.items() != null && !irrPage.items().isEmpty()
                ? irrPage.items().get(0) : null;
        summary.put("latestIrrigationPlan", latestIrrigation);

        List<String> summaryNotes = new ArrayList<>();
        if (latestTabular != null && latestTabular.get("predictedFieldStatus") != null) {
            summaryNotes.add("Agronomic status: " + latestTabular.get("predictedFieldStatus")
                    + (latestTabular.get("predictedWaterNeed") != null ? " (Water Need: " + latestTabular.get("predictedWaterNeed") + ")" : ""));
        } else {
            summaryNotes.add("No completed tabular agronomic analysis recorded yet.");
        }
        if (latestDisease != null && "COMPLETED".equals(latestDisease.get("status"))) {
            summaryNotes.add("Latest leaf inference: " + latestDisease.getOrDefault("diseaseName", latestDisease.get("predictedClass"))
                    + " (Research: " + latestDisease.getOrDefault("researchStatus", "NOT_REQUESTED") + ")");
        } else {
            summaryNotes.add("No completed leaf disease inference yet (Engine: " + diseaseAvail.getOrDefault("status", "MODEL_UNAVAILABLE") + ").");
        }
        if (latestIrrigation != null) {
            summaryNotes.add("Latest irrigation plan: " + latestIrrigation.getOrDefault("recommendationStatus", "UNKNOWN")
                    + " (" + latestIrrigation.getOrDefault("status", "DRAFT") + ")");
        }
        if (anyStaleTelemetry) {
            summaryNotes.add("One or more telemetry readings are older than 24 hours (marked stale).");
        }
        summary.put("intelligenceSummary", summaryNotes);
        return summary;
    }

    public Map<String, Map<String, Object>> getLatestForFarm(String farmId, String uid) {
        authorization.requireFarmReadAccess(farmId, uid);
        Map<String, Map<String, Object>> results = new LinkedHashMap<>();
        if (fieldRepository == null) {
            return results;
        }
        List<Field> farmFields = fieldRepository.findByFarmId(farmId);
        if (farmFields == null || farmFields.isEmpty()) {
            return results;
        }
        List<Field> activeFields = farmFields.stream()
                .filter(f -> f.getStatus() != FieldStatus.ARCHIVED && f.getFieldId() != null && !f.getFieldId().isBlank())
                .toList();
        if (activeFields.isEmpty()) {
            return results;
        }

        List<java.util.function.Supplier<Map<String, Object>>> tasks = new ArrayList<>(activeFields.size());
        for (Field f : activeFields) {
            String canonicalFieldId = f.getFieldId();
            String localFieldId = f.getLocalFieldId();
            tasks.add(() -> {
                try {
                    authorization.requireReadAccess(farmId, canonicalFieldId, uid);
                } catch (UnauthorizedResourceAccessException e) {
                    return null;
                }
                boolean hasDistinctLocal = localFieldId != null && !localFieldId.isBlank() && !localFieldId.equals(canonicalFieldId);
                CursorPage<Map<String, Object>> pageCanonical;
                CursorPage<Map<String, Object>> pageLocal = null;
                if (hasDistinctLocal) {
                    List<CursorPage<Map<String, Object>>> both = runParallelIo(List.of(
                            () -> repository.page("ai_analysis_results", farmId, canonicalFieldId, null, 10, Map.of(), null, null),
                            () -> repository.page("ai_analysis_results", farmId, localFieldId, null, 10, Map.of(), null, null)
                    ));
                    pageCanonical = both.get(0);
                    pageLocal = both.get(1);
                } else {
                    pageCanonical = repository.page("ai_analysis_results", farmId, canonicalFieldId, null, 10, Map.of(), null, null);
                }
                Map<String, Object> chosen = null;
                if (pageCanonical != null && !pageCanonical.items().isEmpty()) {
                    chosen = pageCanonical.items().stream()
                            .filter(item -> !DiseaseAnalysisService.ANALYSIS_TYPE.equals(item.get("analysisType")))
                            .findFirst()
                            .orElse(null);
                }
                if (pageLocal != null && !pageLocal.items().isEmpty()) {
                    Map<String, Object> localItem = pageLocal.items().stream()
                            .filter(item -> !DiseaseAnalysisService.ANALYSIS_TYPE.equals(item.get("analysisType")))
                            .findFirst()
                            .orElse(null);
                    if (localItem != null && (chosen == null || extractEpochMs(localItem) > extractEpochMs(chosen))) {
                        chosen = localItem;
                    }
                }
                return chosen;
            });
        }

        List<Map<String, Object>> fieldResults = runParallelIo(tasks);
        for (int i = 0; i < activeFields.size(); i++) {
            Map<String, Object> chosen = fieldResults.get(i);
            if (chosen != null) {
                Field f = activeFields.get(i);
                results.put(f.getFieldId(), chosen);
                if (f.getLocalFieldId() != null && !f.getLocalFieldId().isBlank()) {
                    results.put(f.getLocalFieldId(), chosen);
                }
            }
        }
        return results;
    }

    private long extractEpochMs(Map<String, Object> record) {
        if (record == null) return 0L;
        Object val = record.get("createdAtEpochMs");
        if (val instanceof Number num) return num.longValue();
        Object createdStr = record.get("createdAt");
        if (createdStr != null) {
            try {
                return Instant.parse(createdStr.toString()).toEpochMilli();
            } catch (Exception ignored) {}
        }
        return 0L;
    }
}
