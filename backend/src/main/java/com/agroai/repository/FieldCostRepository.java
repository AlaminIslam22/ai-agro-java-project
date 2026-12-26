package com.agroai.repository;

import com.agroai.config.FirebaseConfig;
import com.agroai.exception.DatabaseUnavailableException;
import com.agroai.model.FieldCost;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.firebase.cloud.FirestoreClient;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Repository
public class FieldCostRepository {
    private static final String COLLECTION = "field_costs";
    private static final String HISTORY_COLLECTION = "field_cost_history";
    private static final long TIMEOUT_SECONDS = 15L;

    private final FirebaseConfig firebaseConfig;
    private final Environment environment;
    private final Map<String, FieldCost> memoryCosts = new ConcurrentHashMap<>();

    public FieldCostRepository(FirebaseConfig firebaseConfig, Environment environment) {
        this.firebaseConfig = firebaseConfig;
        this.environment = environment;
    }

    @PostConstruct
    public void validateEnvironmentSafety() {
        if (environment != null) {
            List<String> profiles = Arrays.asList(environment.getActiveProfiles());
            boolean isProd = profiles.contains("prod") || profiles.contains("production");
            if (isProd && !firebaseConfig.isInitialized()) {
                throw new IllegalStateException("Production profile requires live Cloud Firestore for FieldCostRepository.");
            }
        }
    }

    private void checkReady() {
        if (firebaseConfig.isConfigured() && !firebaseConfig.isInitialized()) {
            throw new DatabaseUnavailableException("Firebase configured but not initialized.");
        }
    }

    public FieldCost save(FieldCost cost, FieldCost.FieldCostHistory historyEvent) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var batch = db.batch();
                batch.set(db.collection(COLLECTION).document(cost.getCostId()), toMap(cost));
                if (historyEvent != null) {
                    batch.set(db.collection(HISTORY_COLLECTION).document(historyEvent.getHistoryId()), historyToMap(historyEvent));
                }
                batch.commit().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return cost;
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to persist field cost atomically: " + e.getMessage(), e);
            }
        }
        memoryCosts.put(cost.getCostId(), cost);
        return cost;
    }

    public Optional<FieldCost> findById(String costId) {
        if (costId == null || costId.isBlank()) return Optional.empty();
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                DocumentSnapshot doc = db.collection(COLLECTION).document(costId).get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return doc.exists() ? Optional.ofNullable(fromMap(doc.getData())) : Optional.empty();
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to read field cost: " + e.getMessage(), e);
            }
        }
        return Optional.ofNullable(memoryCosts.get(costId));
    }

    public List<FieldCost> findByField(String farmId, String fieldId, boolean includeDeleted) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var docs = db.collection(COLLECTION)
                        .whereEqualTo("farmId", farmId)
                        .whereEqualTo("fieldId", fieldId)
                        .get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getDocuments();
                return mapList(docs, includeDeleted);
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to list field costs: " + e.getMessage(), e);
            }
        }
        return memoryCosts.values().stream()
                .filter(c -> farmId.equals(c.getFarmId()) && fieldId.equals(c.getFieldId()))
                .filter(c -> includeDeleted || !c.isDeleted())
                .sorted(Comparator.comparing(FieldCost::getCostDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    public List<FieldCost> findByFarm(String farmId, boolean includeDeleted) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var docs = db.collection(COLLECTION)
                        .whereEqualTo("farmId", farmId)
                        .get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getDocuments();
                return mapList(docs, includeDeleted);
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to list farm costs: " + e.getMessage(), e);
            }
        }
        return memoryCosts.values().stream()
                .filter(c -> farmId.equals(c.getFarmId()))
                .filter(c -> includeDeleted || !c.isDeleted())
                .sorted(Comparator.comparing(FieldCost::getCostDate, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    private List<FieldCost> mapList(List<QueryDocumentSnapshot> docs, boolean includeDeleted) {
        List<FieldCost> result = new ArrayList<>();
        for (QueryDocumentSnapshot doc : docs) {
            FieldCost c = fromMap(doc.getData());
            if (c != null && (includeDeleted || !c.isDeleted())) {
                result.add(c);
            }
        }
        result.sort(Comparator.comparing(FieldCost::getCostDate, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    private Map<String, Object> toMap(FieldCost c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("costId", c.getCostId());
        m.put("farmId", c.getFarmId());
        m.put("fieldId", c.getFieldId());
        m.put("fieldName", c.getFieldName());
        m.put("title", c.getTitle());
        m.put("category", c.getCategory());
        // Store exact decimal string to prevent floating-point drift in Firestore.
        m.put("amount", c.getAmount() != null ? c.getAmount().toPlainString() : "0");
        m.put("currency", c.getCurrency());
        m.put("costDate", c.getCostDate());
        m.put("description", c.getDescription());
        m.put("createdBy", c.getCreatedBy());
        m.put("createdAt", c.getCreatedAt() != null ? c.getCreatedAt().toString() : Instant.now().toString());
        m.put("updatedBy", c.getUpdatedBy());
        m.put("updatedAt", c.getUpdatedAt() != null ? c.getUpdatedAt().toString() : Instant.now().toString());
        m.put("deleted", c.isDeleted());
        m.put("deletedBy", c.getDeletedBy());
        m.put("deletedAt", c.getDeletedAt() != null ? c.getDeletedAt().toString() : null);
        m.put("deletionReason", c.getDeletionReason());
        m.put("version", c.getVersion());
        m.put("history", c.getHistory().stream().map(this::historyToMap).toList());
        return m;
    }

    private Map<String, Object> historyToMap(FieldCost.FieldCostHistory h) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("historyId", h.getHistoryId());
        m.put("costId", h.getCostId());
        m.put("farmId", h.getFarmId());
        m.put("fieldId", h.getFieldId());
        m.put("eventType", h.getEventType());
        m.put("previousAmount", h.getPreviousAmount() != null ? h.getPreviousAmount().toPlainString() : null);
        m.put("newAmount", h.getNewAmount() != null ? h.getNewAmount().toPlainString() : null);
        m.put("previousCategory", h.getPreviousCategory());
        m.put("newCategory", h.getNewCategory());
        m.put("note", h.getNote());
        m.put("actorUid", h.getActorUid());
        m.put("createdAt", h.getCreatedAt() != null ? h.getCreatedAt().toString() : Instant.now().toString());
        return m;
    }

    @SuppressWarnings("unchecked")
    private FieldCost fromMap(Map<String, Object> m) {
        if (m == null) return null;
        FieldCost c = new FieldCost();
        c.setCostId(str(m.get("costId")));
        c.setFarmId(str(m.get("farmId")));
        c.setFieldId(str(m.get("fieldId")));
        c.setFieldName(str(m.get("fieldName")));
        c.setTitle(str(m.get("title")));
        c.setCategory(str(m.get("category")));
        c.setAmount(dec(m.get("amount")));
        c.setCurrency(str(m.get("currency")) != null ? str(m.get("currency")) : FieldCost.DEFAULT_CURRENCY);
        c.setCostDate(str(m.get("costDate")));
        c.setDescription(str(m.get("description")));
        c.setCreatedBy(str(m.get("createdBy")));
        c.setCreatedAt(parseInstant(m.get("createdAt")));
        c.setUpdatedBy(str(m.get("updatedBy")));
        c.setUpdatedAt(parseInstant(m.get("updatedAt")));
        c.setDeleted(Boolean.TRUE.equals(m.get("deleted")));
        c.setDeletedBy(str(m.get("deletedBy")));
        c.setDeletedAt(m.get("deletedAt") != null ? parseInstant(m.get("deletedAt")) : null);
        c.setDeletionReason(str(m.get("deletionReason")));
        c.setVersion(m.get("version") instanceof Number n ? n.intValue() : 1);

        Object rawHistory = m.get("history");
        if (rawHistory instanceof List<?> list) {
            List<FieldCost.FieldCostHistory> history = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> hm) {
                    Map<String, Object> map = (Map<String, Object>) hm;
                    FieldCost.FieldCostHistory h = new FieldCost.FieldCostHistory();
                    h.setHistoryId(str(map.get("historyId")));
                    h.setCostId(str(map.get("costId")));
                    h.setFarmId(str(map.get("farmId")));
                    h.setFieldId(str(map.get("fieldId")));
                    h.setEventType(str(map.get("eventType")));
                    h.setPreviousAmount(map.get("previousAmount") != null ? dec(map.get("previousAmount")) : null);
                    h.setNewAmount(map.get("newAmount") != null ? dec(map.get("newAmount")) : null);
                    h.setPreviousCategory(str(map.get("previousCategory")));
                    h.setNewCategory(str(map.get("newCategory")));
                    h.setNote(str(map.get("note")));
                    h.setActorUid(str(map.get("actorUid")));
                    h.setCreatedAt(parseInstant(map.get("createdAt")));
                    history.add(h);
                }
            }
            c.setHistory(history);
        }
        return c;
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }
    private static BigDecimal dec(Object o) {
        if (o == null) return BigDecimal.ZERO;
        try { return new BigDecimal(o.toString()); } catch (Exception e) { return BigDecimal.ZERO; }
    }
    private static Instant parseInstant(Object o) {
        if (o == null) return Instant.now();
        try { return Instant.parse(o.toString()); } catch (Exception e) { return Instant.now(); }
    }
}
