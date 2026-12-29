package com.agroai.service;

import com.agroai.exception.FieldNotFoundException;
import com.agroai.exception.MonitoringServiceUnavailableException;
import com.agroai.exception.UnauthorizedResourceAccessException;
import com.agroai.model.Field;
import com.agroai.model.FieldStatus;
import com.agroai.monitoring.CropImageService;
import com.agroai.monitoring.ImageStorage;
import com.agroai.monitoring.MonitoringActivity;
import com.agroai.monitoring.MonitoringAuthorizationService;
import com.agroai.monitoring.StorageKeyValidator;
import com.agroai.repository.CursorPage;
import com.agroai.repository.FieldMonitoringRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.util.ConcurrentIo;
import com.agroai.util.CursorPagination;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

@Service
public class DiseaseAnalysisService {
    public static final String ANALYSIS_TYPE = "DISEASE_DETECTION";

    private final FieldMonitoringRepository repository;
    private final CropImageService images;
    private final MonitoringAuthorizationService authorization;
    private final AiInferenceClient aiClient;
    private final FieldRepository fieldRepository;
    private final DiseaseResearchService researchService;
    private ObjectProvider<ImageStorage> storageProvider;
    private ConcurrentIo ioConcurrency;
    private Executor analysisTaskExecutor;

    public DiseaseAnalysisService(FieldMonitoringRepository repository, CropImageService images,
            MonitoringAuthorizationService authorization, AiInferenceClient aiClient) {
        this(repository, images, authorization, aiClient, null, null);
    }

    public DiseaseAnalysisService(FieldMonitoringRepository repository, CropImageService images,
            MonitoringAuthorizationService authorization, AiInferenceClient aiClient,
            FieldRepository fieldRepository) {
        this(repository, images, authorization, aiClient, fieldRepository, null);
    }

    @Autowired
    public DiseaseAnalysisService(FieldMonitoringRepository repository, CropImageService images,
            MonitoringAuthorizationService authorization, AiInferenceClient aiClient,
            FieldRepository fieldRepository, DiseaseResearchService researchService) {
        this.repository = repository;
        this.images = images;
        this.authorization = authorization;
        this.aiClient = aiClient;
        this.fieldRepository = fieldRepository;
        this.researchService = researchService;
    }

    @Autowired(required = false)
    public void setStorageProvider(ObjectProvider<ImageStorage> storageProvider) {
        this.storageProvider = storageProvider;
    }

    @Autowired(required = false)
    public void setIoConcurrency(@Qualifier("ioConcurrency") ConcurrentIo ioConcurrency) {
        this.ioConcurrency = ioConcurrency;
    }

    @Autowired(required = false)
    public void setAnalysisTaskExecutor(@Qualifier("analysisTaskExecutor") Executor analysisTaskExecutor) {
        this.analysisTaskExecutor = analysisTaskExecutor;
    }

    private <T> List<T> runParallelIo(List<java.util.function.Supplier<T>> tasks) {
        if (ioConcurrency != null) {
            return ioConcurrency.runAll(tasks);
        }
        try (ConcurrentIo local = new ConcurrentIo()) {
            return local.runAll(tasks);
        }
    }

    public Map<String, Object> submit(String farmId, String fieldId, String imageId, String uid, String idempotencyKey) {
        return submit(farmId, fieldId, imageId, uid, idempotencyKey, false);
    }

    public Map<String, Object> submit(String farmId, String fieldId, String imageId, String uid,
                                      String idempotencyKey, boolean async) {
        Field authorizedField = authorization.requireWriteAccess(farmId, fieldId, uid);
        String canonicalFieldId = authorizedField != null && authorizedField.getFieldId() != null
                ? authorizedField.getFieldId()
                : fieldId;

        Map<String, Object> image = images.get(farmId, canonicalFieldId, imageId, uid);
        if (idempotencyKey != null && !idempotencyKey.isBlank() && !idempotencyKey.matches("[A-Za-z0-9._:-]{1,100}")) {
            throw new IllegalArgumentException("Idempotency key contains unsupported characters");
        }
        String analysisId = idempotencyKey == null || idempotencyKey.isBlank() ? "analysis_" + UUID.randomUUID()
                : "analysis_" + UUID.nameUUIDFromBytes((farmId + "|" + canonicalFieldId + "|" + uid + "|" + idempotencyKey)
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var existing = repository.find("ai_analysis_results", analysisId);
        if (existing.isPresent()) {
            Map<String, Object> prior = existing.get();
            if (!imageId.equals(prior.get("imageId")) || !uid.equals(prior.get("initiatedByUid"))) {
                throw new IllegalArgumentException("Idempotency key was already used for another analysis");
            }
            return prior;
        }
        Instant now = Instant.now();
        String uploaderRole = authorization.resolveActorRole(farmId, canonicalFieldId, uid);
        Map<String, Object> analysis = new LinkedHashMap<>();
        analysis.put("analysisId", analysisId);
        analysis.put("analysisType", ANALYSIS_TYPE);
        analysis.put("farmId", farmId);
        analysis.put("fieldId", canonicalFieldId);
        analysis.put("fieldName", authorizedField != null ? authorizedField.getName() : null);
        analysis.put("cropType", authorizedField != null && authorizedField.getCropType() != null
                ? authorizedField.getCropType().name()
                : null);
        analysis.put("imageId", imageId);
        analysis.put("originalFilename", image.get("originalFilename"));
        analysis.put("imageStorageKey", image.get("storageKey"));
        analysis.put("initiatedByUid", uid);
        analysis.put("submittedBy", uid);
        analysis.put("uploaderRole", uploaderRole);
        analysis.put("status", "PENDING");
        analysis.put("predictedClass", null);
        analysis.put("diseaseName", null);
        analysis.put("predictedClassId", null);
        analysis.put("classIndex", null);
        analysis.put("confidenceScore", null);
        analysis.put("confidence", null);
        analysis.put("isHealthy", null);
        analysis.put("topPredictions", List.of());
        analysis.put("modelName", null);
        analysis.put("modelVersion", null);
        analysis.put("preprocessingVersion", null);
        analysis.put("completedAt", null);
        analysis.put("failureReason", null);
        analysis.put("isMock", false);
        analysis.put("createdAt", now.toString());
        analysis.put("createdAtEpochMs", now.toEpochMilli());
        try {
            repository.createWithActivity("ai_analysis_results", analysisId, analysis,
                    MonitoringActivity.create(farmId, canonicalFieldId, uid, "DISEASE_ANALYSIS_REQUESTED", "ANALYSIS", analysisId, "Disease analysis requested"));
        } catch (IllegalArgumentException duplicateRace) {
            // Concurrent idempotent retry won the race; return the persisted record after scope check.
            var raced = repository.find("ai_analysis_results", analysisId);
            if (raced.isPresent() && imageId.equals(raced.get().get("imageId")) && uid.equals(raced.get().get("initiatedByUid"))) {
                return raced.get();
            }
            throw duplicateRace;
        }

        if (async) {
            Map<String, Object> analysisCopy = new LinkedHashMap<>(analysis);
            Map<String, Object> imageCopy = new LinkedHashMap<>(image);
            Map<String, String> mdcSnapshot = MDC.getCopyOfContextMap();
            Executor targetExecutor = analysisTaskExecutor != null ? analysisTaskExecutor : java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();
            CompletableFuture.runAsync(() -> {
                Map<String, String> prev = MDC.getCopyOfContextMap();
                if (mdcSnapshot != null) MDC.setContextMap(mdcSnapshot); else MDC.clear();
                try {
                    executeDiseaseInference(farmId, canonicalFieldId, imageId, uid, analysisId, analysisCopy, imageCopy);
                } finally {
                    if (prev != null) MDC.setContextMap(prev); else MDC.clear();
                }
            }, targetExecutor);
            analysis.put("id", analysisId);
            return new LinkedHashMap<>(analysis);
        }

        executeDiseaseInference(farmId, canonicalFieldId, imageId, uid, analysisId, analysis, image);
        analysis.put("id", analysisId);
        return analysis;
    }

    private void executeDiseaseInference(String farmId, String canonicalFieldId, String imageId,
                                         String uid, String analysisId,
                                         Map<String, Object> analysis, Map<String, Object> image) {
        analysis.put("status", "PROCESSING");
        analysis.put("updatedAt", Instant.now().toString());
        repository.updateWithActivity("ai_analysis_results", analysisId, analysis,
                MonitoringActivity.create(farmId, canonicalFieldId, uid, "DISEASE_ANALYSIS_PROCESSING", "ANALYSIS", analysisId, "Disease analysis processing started"));
        try {
            ImageStorage.StoredImage content = images.content(farmId, canonicalFieldId, imageId, uid);
            Map<String, Object> result = aiClient.inferDisease(content.content(), content.contentType());
            applyValidatedResult(analysis, result);
        } catch (Exception e) {
            analysis.put("status", "FAILED");
            analysis.put("isHealthy", null);
            String errorCode = e instanceof MonitoringServiceUnavailableException ? "IMAGE_STORAGE_UNAVAILABLE" :
                    (e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().contains("not configured")
                            ? "AI_SERVICE_AUTH_NOT_CONFIGURED" : "AI_SERVICE_UNAVAILABLE");
            analysis.put("errorCode", errorCode);
            String reason = e.getMessage() != null && !e.getMessage().isBlank() ? e.getMessage() : "Inference service error";
            analysis.put("failureReason", reason);
            analysis.put("errorMessage", "Disease analysis could not be completed because the inference service is unavailable or returned an invalid response.");
            analysis.put("limitations", List.of("No disease prediction or confidence was produced."));
        }
        Instant finishedAt = Instant.now();
        analysis.put("updatedAt", finishedAt.toString());
        analysis.put("updatedAtEpochMs", finishedAt.toEpochMilli());
        repository.updateWithActivity("ai_analysis_results", analysisId, analysis,
                MonitoringActivity.create(farmId, canonicalFieldId, uid, "DISEASE_ANALYSIS_" + analysis.get("status"), "ANALYSIS", analysisId,
                        "Disease analysis status: " + analysis.get("status")));

        image.put("analysisId", analysisId);
        image.put("processingStatus", analysis.get("status"));
        repository.updateWithActivity("field_images", imageId, image,
                MonitoringActivity.create(farmId, canonicalFieldId, uid, "CROP_IMAGE_ANALYSIS_LINKED", "IMAGE", imageId, "Image linked to analysis"));

        if (researchService != null && "COMPLETED".equals(analysis.get("status"))) {
            try {
                Map<String, Object> research = researchService.triggerAsync(farmId, canonicalFieldId, analysisId, uid);
                analysis.put("researchStatus", research.getOrDefault("researchStatus", "PENDING"));
                analysis.put("latestResearchId", research.get("researchId"));
            } catch (Exception ignored) {
                // Research worker errors must never invalidate a completed disease analysis.
            }
        }
    }

    private static void applyValidatedResult(Map<String, Object> analysis, Map<String, Object> result) {
        Object status = result.get("status");
        if ("MODEL_UNAVAILABLE".equals(status)) {
            if (result.get("predicted_class") != null || result.get("predicted_class_id") != null ||
                    result.get("confidence_score") != null || Boolean.TRUE.equals(result.get("is_mock"))) {
                throw new IllegalStateException("AI service returned a contradictory unavailable response");
            }
            analysis.put("status", "MODEL_UNAVAILABLE");
            analysis.put("isHealthy", null);
            analysis.put("errorCode", result.getOrDefault("error_code", "MODEL_UNAVAILABLE"));
            analysis.put("errorMessage", result.getOrDefault("message", "A trained, evaluated model must be supplied before disease inference is available."));
            analysis.put("failureReason", result.getOrDefault("error_code", "MODEL_UNAVAILABLE"));
            analysis.put("limitations", result.getOrDefault("limitations", List.of("No disease prediction or confidence was produced.")));
            analysis.put("modelName", result.get("model_name"));
            analysis.put("modelVersion", result.get("model_version"));
            return;
        }
        if (!"COMPLETED".equals(status) || Boolean.TRUE.equals(result.get("is_mock"))) {
            throw new IllegalStateException("AI response status is invalid");
        }
        String predictedClass = String.valueOf(result.get("predicted_class"));
        String modelName = String.valueOf(result.get("model_name"));
        String modelVersion = String.valueOf(result.get("model_version"));
        Object score = result.get("confidence_score");
        if (predictedClass.isBlank() || "null".equals(predictedClass) || modelName.isBlank() || "null".equals(modelName) ||
                modelVersion.isBlank() || "null".equals(modelVersion) || !(score instanceof Number number) ||
                !Double.isFinite(number.doubleValue()) || number.doubleValue() < 0 || number.doubleValue() > 1) {
            throw new IllegalStateException("AI response omitted required result fields");
        }
        double scoreVal = number.doubleValue();
        double confidencePct = result.get("confidence") instanceof Number pct && Double.isFinite(pct.doubleValue())
                ? pct.doubleValue()
                : Math.round(scoreVal * 10000.0) / 100.0;

        Integer classIndex = null;
        Object rawIdx = result.get("classIndex");
        if (rawIdx instanceof Number n) {
            classIndex = n.intValue();
        } else if (result.get("predicted_class_id") != null) {
            try {
                classIndex = Integer.parseInt(String.valueOf(result.get("predicted_class_id")));
            } catch (NumberFormatException ignored) {
            }
        }

        Boolean isHealthy = result.get("isHealthy") instanceof Boolean b ? b : null;

        analysis.put("status", "COMPLETED");
        analysis.put("predictedClass", predictedClass);
        analysis.put("diseaseName", result.get("diseaseName") != null ? String.valueOf(result.get("diseaseName")) : predictedClass);
        analysis.put("predictedClassId", result.get("predicted_class_id"));
        analysis.put("classIndex", classIndex);
        analysis.put("confidenceScore", scoreVal);
        analysis.put("confidence", confidencePct);
        analysis.put("confidenceSemantics", result.get("confidence_semantics"));
        analysis.put("isHealthy", isHealthy);
        analysis.put("topPredictions", result.getOrDefault("topPredictions", List.of()));
        analysis.put("alternatives", result.getOrDefault("alternatives", List.of()));
        analysis.put("modelName", modelName);
        analysis.put("modelVersion", modelVersion);
        analysis.put("preprocessingVersion", result.get("preprocessingVersion"));
        analysis.put("limitations", result.getOrDefault("limitations", List.of()));
        analysis.put("completedAt", Instant.now().toString());
        analysis.put("errorCode", null);
        analysis.put("errorMessage", null);
        analysis.put("failureReason", null);
    }

    public Map<String, Object> get(String farmId, String fieldId, String analysisId, String uid) {
        Field authorizedField = authorization.requireReadAccess(farmId, fieldId, uid);
        String canonicalFieldId = authorizedField != null && authorizedField.getFieldId() != null
                ? authorizedField.getFieldId()
                : fieldId;
        Map<String, Object> result = repository.find("ai_analysis_results", analysisId)
                .orElseThrow(() -> new FieldNotFoundException(analysisId));
        if (!farmId.equals(result.get("farmId")) || !canonicalFieldId.equals(result.get("fieldId"))) {
            throw new FieldNotFoundException(analysisId);
        }
        return result;
    }

    public CursorPage<Map<String, Object>> list(String farmId, String fieldId, String uid, String cursor, Integer size) {
        return list(farmId, fieldId, uid, cursor, size, null, null);
    }

    public CursorPage<Map<String, Object>> list(String farmId, String fieldId, String uid, String cursor, Integer size,
                                                Long fromEpochMs, Long toEpochMs) {
        Field authorizedField = authorization.requireReadAccess(farmId, fieldId, uid);
        String canonicalFieldId = authorizedField != null && authorizedField.getFieldId() != null
                ? authorizedField.getFieldId()
                : fieldId;
        if (fromEpochMs != null && toEpochMs != null && fromEpochMs > toEpochMs) {
            throw new IllegalArgumentException("fromEpochMs must be earlier than toEpochMs");
        }
        int requestedSize = CursorPagination.validatePageSize(size);
        CursorPage<Map<String, Object>> rawPage = repository.page("ai_analysis_results", farmId, canonicalFieldId,
                CursorPagination.decode(cursor), requestedSize, Map.of("analysisType", ANALYSIS_TYPE), fromEpochMs, toEpochMs);
        List<Map<String, Object>> diseaseOnly = rawPage.items().stream()
                .filter(DiseaseAnalysisService::isDiseaseRecord)
                .filter(item -> farmId.equals(item.get("farmId")) && canonicalFieldId.equals(item.get("fieldId")))
                .toList();
        return new CursorPage<>(diseaseOnly, rawPage.nextCursor(), rawPage.hasNext());
    }

    /**
     * Lists disease analyses across all authorized fields of a farm (or a single field when fieldId is provided),
     * sorted newest-first with cursor pagination.
     */
    public CursorPage<Map<String, Object>> listForFarm(String farmId, String uid, String fieldId, String cursor, Integer size) {
        if (fieldId != null && !fieldId.isBlank()) {
            return list(farmId, fieldId.trim(), uid, cursor, size);
        }
        authorization.requireFarmReadAccess(farmId, uid);
        int requestedSize = CursorPagination.validatePageSize(size);
        if (fieldRepository == null) {
            return new CursorPage<>(List.of(), null, false);
        }
        List<Field> farmFields = fieldRepository.findByFarmId(farmId);
        if (farmFields == null || farmFields.isEmpty()) {
            return new CursorPage<>(List.of(), null, false);
        }

        List<Field> activeFields = farmFields.stream()
                .filter(f -> f.getStatus() != FieldStatus.ARCHIVED && f.getFieldId() != null && !f.getFieldId().isBlank())
                .toList();
        List<java.util.function.Supplier<List<Map<String, Object>>>> tasks = new ArrayList<>(activeFields.size());
        for (Field f : activeFields) {
            String canonicalFieldId = f.getFieldId();
            tasks.add(() -> {
                try {
                    authorization.requireReadAccess(farmId, canonicalFieldId, uid);
                } catch (UnauthorizedResourceAccessException e) {
                    return List.of();
                }
                CursorPage<Map<String, Object>> fieldPage = repository.page(
                        "ai_analysis_results", farmId, canonicalFieldId,
                        null, CursorPagination.MAX_PAGE_SIZE, Map.of("analysisType", ANALYSIS_TYPE), null, null);
                if (fieldPage == null || fieldPage.items() == null) {
                    return List.of();
                }
                return fieldPage.items().stream()
                        .filter(DiseaseAnalysisService::isDiseaseRecord)
                        .toList();
            });
        }
        List<Map<String, Object>> collected = new ArrayList<>();
        for (List<Map<String, Object>> items : runParallelIo(tasks)) {
            collected.addAll(items);
        }

        collected.sort((a, b) -> {
            int cmp = Long.compare(epochMs(b), epochMs(a));
            if (cmp != 0) return cmp;
            String idA = String.valueOf(a.getOrDefault("analysisId", a.getOrDefault("id", "")));
            String idB = String.valueOf(b.getOrDefault("analysisId", b.getOrDefault("id", "")));
            return idB.compareTo(idA);
        });

        String afterId = CursorPagination.decode(cursor);
        int startIndex = 0;
        if (afterId != null) {
            for (int i = 0; i < collected.size(); i++) {
                Object recId = collected.get(i).getOrDefault("analysisId", collected.get(i).get("id"));
                if (afterId.equals(recId)) {
                    startIndex = i + 1;
                    break;
                }
            }
        }
        int endIndex = Math.min(startIndex + requestedSize, collected.size());
        List<Map<String, Object>> pageItems = startIndex < collected.size()
                ? collected.subList(startIndex, endIndex)
                : List.of();
        boolean hasNext = endIndex < collected.size();
        String nextCursor = hasNext && !pageItems.isEmpty()
                ? String.valueOf(pageItems.get(pageItems.size() - 1).getOrDefault("analysisId", pageItems.get(pageItems.size() - 1).get("id")))
                : null;
        return new CursorPage<>(pageItems, nextCursor, hasNext);
    }

    /**
     * Retrieves the permanent historical crop image associated with a disease analysis record
     * by resolving imageStorageKey directly from ai_analysis_results.
     */
    public ImageStorage.StoredImage getAnalysisImage(String farmId, String fieldId, String analysisId, String uid) {
        Map<String, Object> analysis = get(farmId, fieldId, analysisId, uid);
        if (!isDiseaseRecord(analysis)) {
            throw new FieldNotFoundException(analysisId);
        }
        Object rawKey = analysis.get("imageStorageKey");
        String storageKey = rawKey != null ? String.valueOf(rawKey).trim() : null;
        if (storageKey == null || storageKey.isBlank()
                || !StorageKeyValidator.belongsToNamespace(storageKey, StorageKeyValidator.NAMESPACE_CROP_IMAGES)) {
            throw new FieldNotFoundException(analysisId);
        }
        ImageStorage storage = storageProvider != null ? storageProvider.getIfAvailable() : null;
        if (storage == null) {
            throw new MonitoringServiceUnavailableException("Image storage provider is not configured");
        }
        try {
            return storage.get(storageKey).orElseThrow(() -> new FieldNotFoundException(analysisId));
        } catch (IOException e) {
            throw new MonitoringServiceUnavailableException("Image storage is temporarily unavailable", e);
        }
    }

    private static long epochMs(Map<String, Object> record) {
        Object raw = record.get("createdAtEpochMs");
        return raw instanceof Number n ? n.longValue() : 0L;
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
            tasks.add(() -> {
                try {
                    authorization.requireReadAccess(farmId, canonicalFieldId, uid);
                } catch (UnauthorizedResourceAccessException e) {
                    return null;
                }
                CursorPage<Map<String, Object>> page = repository.page("ai_analysis_results", farmId, canonicalFieldId,
                        null, 15, Map.of("analysisType", ANALYSIS_TYPE), null, null);
                if (page == null || page.items() == null) {
                    return null;
                }
                return page.items().stream()
                        .filter(DiseaseAnalysisService::isDiseaseRecord)
                        .filter(item -> farmId.equals(item.get("farmId")) && canonicalFieldId.equals(item.get("fieldId")))
                        .findFirst()
                        .orElse(null);
            });
        }
        List<Map<String, Object>> fieldResults = runParallelIo(tasks);
        for (int i = 0; i < activeFields.size(); i++) {
            Map<String, Object> latest = fieldResults.get(i);
            if (latest != null) {
                Field f = activeFields.get(i);
                results.put(f.getFieldId(), latest);
                if (f.getLocalFieldId() != null && !f.getLocalFieldId().isBlank() && !results.containsKey(f.getLocalFieldId())) {
                    results.put(f.getLocalFieldId(), latest);
                }
            }
        }
        return results;
    }

    public static boolean isDiseaseRecord(Map<String, Object> record) {
        if (record == null) return false;
        return ANALYSIS_TYPE.equals(record.get("analysisType"));
    }

    public Map<String, Object> availability(String farmId, String fieldId, String uid) {
        authorization.requireReadAccess(farmId, fieldId, uid);
        try {
            Map<String, Object> result = aiClient.availability();
            if (Boolean.TRUE.equals(result.get("available")) && "AVAILABLE".equals(result.get("status"))) return result;
            Map<String, Object> unavailable = new LinkedHashMap<>(result);
            unavailable.put("available", false);
            unavailable.put("status", "MODEL_UNAVAILABLE");
            unavailable.putIfAbsent("message", "A trained, evaluated model must be supplied before disease inference is available.");
            return unavailable;
        } catch (RuntimeException e) {
            boolean authMissing = e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().contains("not configured");
            return Map.of("available", false,
                    "status", authMissing ? "AI_SERVICE_AUTH_NOT_CONFIGURED" : "AI_SERVICE_UNAVAILABLE",
                    "error_code", authMissing ? "AI_SERVICE_AUTH_NOT_CONFIGURED" : "AI_SERVICE_UNAVAILABLE",
                    "message", authMissing ? "Disease inference is unavailable because backend service authentication is not configured."
                            : "Disease inference is temporarily unavailable because the AI service could not be reached.");
        }
    }

    public Map<String, Object> listModels(String farmId, String fieldId, String uid) {
        authorization.requireReadAccess(farmId, fieldId, uid);
        try {
            return aiClient.listDiseaseModels();
        } catch (RuntimeException e) {
            boolean authMissing = e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().contains("not configured");
            return Map.of(
                    "models", List.of(),
                    "default_mode", "AUTO_DUAL",
                    "available_count", 0,
                    "total_count", 0,
                    "error_code", authMissing ? "AI_SERVICE_AUTH_NOT_CONFIGURED" : "AI_SERVICE_UNAVAILABLE",
                    "message", authMissing
                            ? "Disease models registry is unavailable because backend service authentication is not configured."
                            : "Disease models registry is temporarily unavailable because the AI service could not be reached."
            );
        }
    }

    public Map<String, Object> submitHybrid(String farmId, String fieldId, String imageId, String uid,
            String mode, String modelId, String selectedCrop) {
        Field authorizedField = authorization.requireWriteAccess(farmId, fieldId, uid);
        String canonicalFieldId = authorizedField != null && authorizedField.getFieldId() != null
                ? authorizedField.getFieldId()
                : fieldId;
        String resolvedMode = (mode == null || mode.isBlank()) ? "AUTO_DUAL" : mode.trim().toUpperCase();
        if (!"AUTO_DUAL".equals(resolvedMode) && !"MANUAL".equals(resolvedMode)) {
            throw new IllegalArgumentException("Invalid prediction mode. Expected AUTO_DUAL or MANUAL.");
        }
        String resolvedCrop = (selectedCrop != null && !selectedCrop.isBlank())
                ? selectedCrop.trim()
                : (authorizedField != null && authorizedField.getCropType() != null ? authorizedField.getCropType().name() : null);

        ImageStorage.StoredImage content = images.content(farmId, canonicalFieldId, imageId, uid);
        String analysisId = "analysis_" + UUID.randomUUID();
        Instant now = Instant.now();
        try {
            Map<String, Object> result = aiClient.inferDiseaseHybrid(
                    content.content(), content.contentType(), resolvedMode, modelId, resolvedCrop);
            Map<String, Object> envelope = new LinkedHashMap<>(result);
            envelope.put("id", analysisId);
            envelope.put("analysisId", analysisId);
            envelope.put("analysisType", ANALYSIS_TYPE);
            envelope.put("farmId", farmId);
            envelope.put("fieldId", canonicalFieldId);
            envelope.put("fieldName", authorizedField != null ? authorizedField.getName() : null);
            envelope.put("imageId", imageId);
            envelope.put("initiatedByUid", uid);
            envelope.put("submittedBy", uid);
            envelope.put("predictionMode", resolvedMode);
            envelope.put("winner", null);
            envelope.put("isMock", false);
            envelope.put("createdAt", now.toString());
            envelope.put("createdAtEpochMs", now.toEpochMilli());
            envelope.put("completedAt", now.toString());

            // Deterministic primary prediction selection (winner stays null because raw confidences are uncalibrated)
            Object modelsObj = result.get("models");
            Map<?, ?> primaryModel = null;
            Map<?, ?> otherModel = null;
            String primarySelectionStatus = null;
            String primarySelectionPolicy = null;
            String primarySelectionReason = null;
            if ("MANUAL".equals(resolvedMode) && modelId != null && modelsObj instanceof Map<?, ?> modelsMap
                    && modelsMap.get(modelId) instanceof Map<?, ?> chosen && "AVAILABLE".equals(chosen.get("status"))) {
                primaryModel = chosen;
                primarySelectionStatus = "MANUAL_SELECTED";
                primarySelectionPolicy = "USER_MANUAL_SELECTION";
                primarySelectionReason = "User explicitly selected " + chosen.get("display_name") + ".";
            } else if ("AUTO_DUAL".equals(resolvedMode) && modelsObj instanceof Map<?, ?> modelsMap) {
                List<Map<?, ?>> available = new ArrayList<>();
                for (Object val : modelsMap.values()) {
                    if (val instanceof Map<?, ?> m && "AVAILABLE".equals(m.get("status"))) {
                        available.add(m);
                    }
                }
                if (available.size() == 1) {
                    primaryModel = available.get(0);
                    primarySelectionStatus = "SINGLE_MODEL_AVAILABLE";
                    primarySelectionPolicy = "ONLY_AVAILABLE_MODEL";
                    primarySelectionReason = primaryModel.get("display_name") + " was the only model that returned a valid prediction.";
                } else if (available.size() >= 2 && result.get("comparison") instanceof Map<?, ?> comp
                        && "AGREE".equals(comp.get("condition_agreement"))) {
                    // Prefer V2.6 metadata for display consistency when both models agree on the normalized condition
                    Map<?, ?> v26 = modelsMap.get("v2_6") instanceof Map<?, ?> m && "AVAILABLE".equals(m.get("status")) ? m : null;
                    primaryModel = v26 != null ? v26 : available.get(0);
                    otherModel = available.get(0) == primaryModel ? available.get(1) : available.get(0);
                    primarySelectionStatus = "AGREEMENT";
                    primarySelectionPolicy = "NORMALIZED_AGREEMENT";
                    primarySelectionReason = "Both models agreed on the normalized crop and condition.";
                } else if (available.size() >= 2) {
                    // Deterministic provisional tie-breaker (never based on raw softmax comparison):
                    // 1. Prefer the model whose predicted crop matches the selected/field crop.
                    // 2. Otherwise prefer AgroAI V2.6 because it has documented held-out validation/test metadata, while Su 0.1 has none in-repo.
                    Map<?, ?> su01 = modelsMap.get("su_0_1") instanceof Map<?, ?> m && "AVAILABLE".equals(m.get("status")) ? m : null;
                    Map<?, ?> v26 = modelsMap.get("v2_6") instanceof Map<?, ?> m && "AVAILABLE".equals(m.get("status")) ? m : null;
                    boolean suMatchesCrop = su01 != null && !Boolean.TRUE.equals(su01.get("crop_mismatch"));
                    boolean v26MatchesCrop = v26 != null && !Boolean.TRUE.equals(v26.get("crop_mismatch"));

                    if (resolvedCrop != null && !resolvedCrop.isBlank() && v26MatchesCrop && !suMatchesCrop) {
                        primaryModel = v26;
                        otherModel = su01;
                        primarySelectionPolicy = "CROP_COMPATIBILITY_MATCH";
                        primarySelectionReason = "Models disagreed; selected AgroAI V2.6 provisionally because its predicted crop matches the field crop (" + resolvedCrop + ").";
                    } else if (resolvedCrop != null && !resolvedCrop.isBlank() && suMatchesCrop && !v26MatchesCrop) {
                        primaryModel = su01;
                        otherModel = v26;
                        primarySelectionPolicy = "CROP_COMPATIBILITY_MATCH";
                        primarySelectionReason = "Models disagreed; selected Su 0.1 provisionally because its predicted crop matches the field crop (" + resolvedCrop + ").";
                    } else if (v26 != null) {
                        primaryModel = v26;
                        otherModel = su01 != null ? su01 : (available.get(0) == v26 ? available.get(1) : available.get(0));
                        primarySelectionPolicy = "EVALUATED_METADATA_PRIORITY_V26";
                        primarySelectionReason = "Models disagreed without calibrated cross-model scores; selected AgroAI V2.6 provisionally because it carries documented held-out evaluation metadata (Su 0.1 has no real-plant evaluation report in this repo).";
                    } else {
                        primaryModel = available.get(0);
                        otherModel = available.get(1);
                        primarySelectionPolicy = "DETERMINISTIC_FALLBACK_ORDER";
                        primarySelectionReason = "Models disagreed; selected " + primaryModel.get("display_name") + " provisionally using deterministic order.";
                    }
                    primarySelectionStatus = "PROVISIONAL_DISAGREEMENT";
                }
            }
            if (primaryModel != null) {
                envelope.put("predictedClass", primaryModel.get("predicted_class"));
                envelope.put("diseaseName", primaryModel.get("condition") != null ? primaryModel.get("condition") : primaryModel.get("predicted_class"));
                envelope.put("confidenceScore", primaryModel.get("confidence_score"));
                envelope.put("confidence", primaryModel.get("confidence_percent"));
                envelope.put("isHealthy", primaryModel.get("is_healthy"));
                envelope.put("modelName", primaryModel.get("display_name"));
                envelope.put("modelVersion", primaryModel.get("model_version"));
                envelope.put("primarySelectionStatus", primarySelectionStatus);
                envelope.put("primarySelectionPolicy", primarySelectionPolicy);
                envelope.put("primarySelectionReason", primarySelectionReason);
                if (otherModel != null) {
                    Map<String, Object> otherSummary = new LinkedHashMap<>();
                    otherSummary.put("modelId", otherModel.get("model_id"));
                    otherSummary.put("displayName", otherModel.get("display_name"));
                    otherSummary.put("crop", otherModel.get("crop"));
                    otherSummary.put("condition", otherModel.get("condition") != null ? otherModel.get("condition") : otherModel.get("predicted_class"));
                    otherSummary.put("confidencePercent", otherModel.get("confidence_percent"));
                    envelope.put("otherModelSummary", otherSummary);
                }
            }

            try {
                repository.createWithActivity("ai_analysis_results", analysisId, envelope,
                        MonitoringActivity.create(farmId, canonicalFieldId, uid, "HYBRID_DISEASE_ANALYSIS_" + envelope.getOrDefault("status", "COMPLETED"),
                                "ANALYSIS", analysisId, "Hybrid disease analysis (" + resolvedMode + ")"));
            } catch (RuntimeException ignoredPersist) {
                // Do not lose a valid inference response if optional audit persistence fails transiently
            }

            if (researchService != null && primaryModel != null && !"FAILED".equals(envelope.get("status"))) {
                try {
                    Map<String, Object> research = researchService.triggerAsync(farmId, canonicalFieldId, analysisId, uid);
                    envelope.put("researchStatus", research.getOrDefault("researchStatus", "PENDING"));
                    envelope.put("latestResearchId", research.get("researchId"));
                } catch (Exception ignored) {
                    // Research worker errors must never invalidate a completed disease analysis.
                }
            }
            return envelope;
        } catch (RuntimeException e) {
            boolean authMissing = e instanceof IllegalStateException && e.getMessage() != null && e.getMessage().contains("not configured");
            Map<String, Object> failed = new LinkedHashMap<>();
            failed.put("status", "FAILED");
            failed.put("mode", resolvedMode);
            failed.put("requested_model_id", modelId);
            failed.put("selected_crop", resolvedCrop);
            failed.put("partial", false);
            failed.put("models", Map.of());
            failed.put("comparison", Map.of(
                    "comparable", false,
                    "crop_agreement", "NOT_COMPARABLE",
                    "condition_agreement", "NOT_COMPARABLE",
                    "explanation", "Inference service could not be reached."
            ));
            failed.put("winner", null);
            failed.put("error_code", authMissing ? "AI_SERVICE_AUTH_NOT_CONFIGURED" : "AI_SERVICE_UNAVAILABLE");
            failed.put("message", authMissing
                    ? "Hybrid disease inference is unavailable because backend service authentication is not configured."
                    : "Hybrid disease inference is temporarily unavailable because the AI service could not be reached.");
            failed.put("is_mock", false);
            return failed;
        }
    }
}
