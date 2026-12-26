package com.agroai.repository;

import com.agroai.config.FirebaseConfig;
import com.agroai.exception.DatabaseUnavailableException;
import com.agroai.model.AnnualFarmAudit;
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
public class AnnualFarmAuditRepository {
    private static final String COLLECTION = "annual_farm_audits";
    private static final long TIMEOUT_SECONDS = 15L;

    private final FirebaseConfig firebaseConfig;
    private final Environment environment;
    private final Map<String, AnnualFarmAudit> memoryAudits = new ConcurrentHashMap<>();

    public AnnualFarmAuditRepository(FirebaseConfig firebaseConfig, Environment environment) {
        this.firebaseConfig = firebaseConfig;
        this.environment = environment;
    }

    @PostConstruct
    public void validateEnvironmentSafety() {
        if (environment != null) {
            List<String> profiles = Arrays.asList(environment.getActiveProfiles());
            boolean isProd = profiles.contains("prod") || profiles.contains("production");
            if (isProd && !firebaseConfig.isInitialized()) {
                throw new IllegalStateException("Production profile requires live Cloud Firestore for AnnualFarmAuditRepository.");
            }
        }
    }

    private void checkReady() {
        if (firebaseConfig.isConfigured() && !firebaseConfig.isInitialized()) {
            throw new DatabaseUnavailableException("Firebase configured but not initialized.");
        }
    }

    public AnnualFarmAudit save(AnnualFarmAudit audit) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                db.collection(COLLECTION).document(audit.getAuditId()).set(toMap(audit)).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return audit;
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to persist annual farm audit: " + e.getMessage(), e);
            }
        }
        memoryAudits.put(audit.getAuditId(), audit);
        return audit;
    }

    public Optional<AnnualFarmAudit> findById(String auditId) {
        if (auditId == null || auditId.isBlank()) return Optional.empty();
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                DocumentSnapshot doc = db.collection(COLLECTION).document(auditId).get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return doc.exists() ? Optional.ofNullable(fromMap(doc.getData())) : Optional.empty();
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to read annual farm audit: " + e.getMessage(), e);
            }
        }
        return Optional.ofNullable(memoryAudits.get(auditId));
    }

    public List<AnnualFarmAudit> findByFarm(String farmId) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var docs = db.collection(COLLECTION)
                        .whereEqualTo("farmId", farmId)
                        .get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getDocuments();
                List<AnnualFarmAudit> result = new ArrayList<>();
                for (QueryDocumentSnapshot doc : docs) {
                    AnnualFarmAudit a = fromMap(doc.getData());
                    if (a != null) result.add(a);
                }
                result.sort(Comparator.comparingInt(AnnualFarmAudit::getReportingYear).reversed()
                        .thenComparing(Comparator.comparingInt(AnnualFarmAudit::getVersion).reversed()));
                return result;
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to list annual farm audits: " + e.getMessage(), e);
            }
        }
        return memoryAudits.values().stream()
                .filter(a -> farmId.equals(a.getFarmId()))
                .sorted(Comparator.comparingInt(AnnualFarmAudit::getReportingYear).reversed()
                        .thenComparing(Comparator.comparingInt(AnnualFarmAudit::getVersion).reversed()))
                .toList();
    }

    private Map<String, Object> toMap(AnnualFarmAudit a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("auditId", a.getAuditId());
        m.put("farmId", a.getFarmId());
        m.put("farmName", a.getFarmName());
        m.put("reportingYear", a.getReportingYear());
        m.put("reportingPeriodStart", a.getReportingPeriodStart());
        m.put("reportingPeriodEnd", a.getReportingPeriodEnd());
        m.put("periodBasis", a.getPeriodBasis());
        m.put("status", a.getStatus() != null ? a.getStatus().name() : AnnualFarmAudit.AuditStatus.DRAFT.name());
        m.put("version", a.getVersion());
        m.put("previousAuditId", a.getPreviousAuditId());
        m.put("amendmentReason", a.getAmendmentReason());
        m.put("reopenReason", a.getReopenReason());
        m.put("generatedAt", a.getGeneratedAt() != null ? a.getGeneratedAt().toString() : Instant.now().toString());
        m.put("generatedBy", a.getGeneratedBy());
        m.put("finalizedAt", a.getFinalizedAt() != null ? a.getFinalizedAt().toString() : null);
        m.put("finalizedBy", a.getFinalizedBy());
        m.put("fieldCount", a.getFieldCount());
        m.put("orderCount", a.getOrderCount());
        m.put("totalRequestedQuantity", a.getTotalRequestedQuantity());
        m.put("totalApprovedQuantity", a.getTotalApprovedQuantity());
        m.put("totalSuppliedQuantity", a.getTotalSuppliedQuantity());
        m.put("totalReceivedQuantity", a.getTotalReceivedQuantity());
        m.put("totalNotReceivedQuantity", a.getTotalNotReceivedQuantity());
        m.put("totalReturnedQuantity", a.getTotalReturnedQuantity());
        m.put("totalOutstandingQuantity", a.getTotalOutstandingQuantity());
        m.put("totalOperationalCost", a.getTotalOperationalCost() != null ? a.getTotalOperationalCost().toPlainString() : "0");
        m.put("currency", a.getCurrency());
        m.put("sourceOrderIds", a.getSourceOrderIds());
        m.put("sourceCostIds", a.getSourceCostIds());
        m.put("calculationNote", a.getCalculationNote());
        m.put("fieldSnapshots", a.getFieldSnapshots().stream().map(this::snapshotToMap).toList());
        return m;
    }

    private Map<String, Object> snapshotToMap(AnnualFarmAudit.FieldSnapshot s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fieldId", s.getFieldId());
        m.put("fieldName", s.getFieldName());
        m.put("orderCount", s.getOrderCount());
        m.put("requestedQuantity", s.getRequestedQuantity());
        m.put("approvedQuantity", s.getApprovedQuantity());
        m.put("suppliedQuantity", s.getSuppliedQuantity());
        m.put("receivedQuantity", s.getReceivedQuantity());
        m.put("notReceivedQuantity", s.getNotReceivedQuantity());
        m.put("returnedQuantity", s.getReturnedQuantity());
        m.put("outstandingQuantity", s.getOutstandingQuantity());
        m.put("totalCost", s.getTotalCost() != null ? s.getTotalCost().toPlainString() : "0");
        m.put("categoryTotals", decMapToStringMap(s.getCategoryTotals()));
        m.put("monthlyTotals", decMapToStringMap(s.getMonthlyTotals()));
        m.put("orderIds", s.getOrderIds());
        m.put("costIds", s.getCostIds());
        return m;
    }

    @SuppressWarnings("unchecked")
    private AnnualFarmAudit fromMap(Map<String, Object> m) {
        if (m == null) return null;
        AnnualFarmAudit a = new AnnualFarmAudit();
        a.setAuditId(str(m.get("auditId")));
        a.setFarmId(str(m.get("farmId")));
        a.setFarmName(str(m.get("farmName")));
        a.setReportingYear(intVal(m.get("reportingYear")));
        a.setReportingPeriodStart(str(m.get("reportingPeriodStart")));
        a.setReportingPeriodEnd(str(m.get("reportingPeriodEnd")));
        a.setPeriodBasis(str(m.get("periodBasis")));
        a.setStatus(parseStatus(str(m.get("status"))));
        a.setVersion(Math.max(1, intVal(m.get("version"))));
        a.setPreviousAuditId(str(m.get("previousAuditId")));
        a.setAmendmentReason(str(m.get("amendmentReason")));
        a.setReopenReason(str(m.get("reopenReason")));
        a.setGeneratedAt(parseInstant(m.get("generatedAt")));
        a.setGeneratedBy(str(m.get("generatedBy")));
        a.setFinalizedAt(m.get("finalizedAt") != null ? parseInstant(m.get("finalizedAt")) : null);
        a.setFinalizedBy(str(m.get("finalizedBy")));
        a.setFieldCount(intVal(m.get("fieldCount")));
        a.setOrderCount(intVal(m.get("orderCount")));
        a.setTotalRequestedQuantity(dbl(m.get("totalRequestedQuantity")));
        a.setTotalApprovedQuantity(dbl(m.get("totalApprovedQuantity")));
        a.setTotalSuppliedQuantity(dbl(m.get("totalSuppliedQuantity")));
        a.setTotalReceivedQuantity(dbl(m.get("totalReceivedQuantity")));
        a.setTotalNotReceivedQuantity(dbl(m.get("totalNotReceivedQuantity")));
        a.setTotalReturnedQuantity(dbl(m.get("totalReturnedQuantity")));
        a.setTotalOutstandingQuantity(dbl(m.get("totalOutstandingQuantity")));
        a.setTotalOperationalCost(dec(m.get("totalOperationalCost")));
        a.setCurrency(str(m.get("currency")) != null ? str(m.get("currency")) : FieldCost.DEFAULT_CURRENCY);
        if (m.get("sourceOrderIds") instanceof List<?> list) {
            a.setSourceOrderIds(list.stream().map(Object::toString).toList());
        }
        if (m.get("sourceCostIds") instanceof List<?> list) {
            a.setSourceCostIds(list.stream().map(Object::toString).toList());
        }
        if (m.get("calculationNote") != null) {
            a.setCalculationNote(str(m.get("calculationNote")));
        }
        if (m.get("fieldSnapshots") instanceof List<?> list) {
            List<AnnualFarmAudit.FieldSnapshot> snaps = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> sm) {
                    Map<String, Object> map = (Map<String, Object>) sm;
                    AnnualFarmAudit.FieldSnapshot s = new AnnualFarmAudit.FieldSnapshot();
                    s.setFieldId(str(map.get("fieldId")));
                    s.setFieldName(str(map.get("fieldName")));
                    s.setOrderCount(intVal(map.get("orderCount")));
                    s.setRequestedQuantity(dbl(map.get("requestedQuantity")));
                    s.setApprovedQuantity(dbl(map.get("approvedQuantity")));
                    s.setSuppliedQuantity(dbl(map.get("suppliedQuantity")));
                    s.setReceivedQuantity(dbl(map.get("receivedQuantity")));
                    s.setNotReceivedQuantity(dbl(map.get("notReceivedQuantity")));
                    s.setReturnedQuantity(dbl(map.get("returnedQuantity")));
                    s.setOutstandingQuantity(dbl(map.get("outstandingQuantity")));
                    s.setTotalCost(dec(map.get("totalCost")));
                    s.setCategoryTotals(stringMapToDecMap(map.get("categoryTotals")));
                    s.setMonthlyTotals(stringMapToDecMap(map.get("monthlyTotals")));
                    if (map.get("orderIds") instanceof List<?> ol) s.setOrderIds(ol.stream().map(Object::toString).toList());
                    if (map.get("costIds") instanceof List<?> cl) s.setCostIds(cl.stream().map(Object::toString).toList());
                    snaps.add(s);
                }
            }
            a.setFieldSnapshots(snaps);
        }
        return a;
    }

    private static Map<String, String> decMapToStringMap(Map<String, BigDecimal> map) {
        Map<String, String> out = new LinkedHashMap<>();
        if (map != null) {
            map.forEach((k, v) -> out.put(k, v != null ? v.toPlainString() : "0"));
        }
        return out;
    }

    private static Map<String, BigDecimal> stringMapToDecMap(Object raw) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        if (raw instanceof Map<?, ?> map) {
            map.forEach((k, v) -> out.put(k.toString(), dec(v)));
        }
        return out;
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }
    private static int intVal(Object o) { return o instanceof Number n ? n.intValue() : 0; }
    private static double dbl(Object o) { return o instanceof Number n ? n.doubleValue() : 0.0; }
    private static BigDecimal dec(Object o) {
        if (o == null) return BigDecimal.ZERO;
        try { return new BigDecimal(o.toString()); } catch (Exception e) { return BigDecimal.ZERO; }
    }
    private static Instant parseInstant(Object o) {
        if (o == null) return Instant.now();
        try { return Instant.parse(o.toString()); } catch (Exception e) { return Instant.now(); }
    }
    private static AnnualFarmAudit.AuditStatus parseStatus(String s) {
        if (s == null) return AnnualFarmAudit.AuditStatus.DRAFT;
        try { return AnnualFarmAudit.AuditStatus.valueOf(s); } catch (Exception e) { return AnnualFarmAudit.AuditStatus.DRAFT; }
    }
}
