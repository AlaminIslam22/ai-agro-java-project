package com.agroai.repository;

import com.agroai.config.FirebaseConfig;
import com.agroai.exception.DatabaseUnavailableException;
import com.agroai.model.AssetConfirmationStatus;
import com.agroai.model.AssetOrder;
import com.agroai.model.AssetOrderPriority;
import com.agroai.model.AssetOrderStatus;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.firebase.cloud.FirestoreClient;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Repository;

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
public class AssetOrderRepository {
    private static final String COLLECTION = "asset_orders";
    private static final String HISTORY_COLLECTION = "asset_order_history";
    private static final String CONFIRMATION_COLLECTION = "asset_confirmations";
    private static final long TIMEOUT_SECONDS = 15L;

    private final FirebaseConfig firebaseConfig;
    private final Environment environment;
    private final Map<String, AssetOrder> memoryOrders = new ConcurrentHashMap<>();

    public AssetOrderRepository(FirebaseConfig firebaseConfig, Environment environment) {
        this.firebaseConfig = firebaseConfig;
        this.environment = environment;
    }

    @PostConstruct
    public void validateEnvironmentSafety() {
        if (environment != null) {
            List<String> profiles = Arrays.asList(environment.getActiveProfiles());
            boolean isProd = profiles.contains("prod") || profiles.contains("production");
            if (isProd && !firebaseConfig.isInitialized()) {
                throw new IllegalStateException("Production profile requires live Cloud Firestore for AssetOrderRepository.");
            }
        }
    }

    private void checkReady() {
        if (firebaseConfig.isConfigured() && !firebaseConfig.isInitialized()) {
            throw new DatabaseUnavailableException("Firebase configured but not initialized.");
        }
    }

    public Optional<AssetOrder> findById(String orderId) {
        if (orderId == null || orderId.isBlank()) return Optional.empty();
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                DocumentSnapshot doc = db.collection(COLLECTION).document(orderId).get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return doc.exists() ? Optional.ofNullable(fromMap(doc.getData())) : Optional.empty();
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to read asset order: " + e.getMessage(), e);
            }
        }
        return Optional.ofNullable(memoryOrders.get(orderId));
    }

    public Optional<AssetOrder> findByIdempotencyKey(String farmId, String fieldId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) return Optional.empty();
        return findByField(farmId, fieldId, null, 200).stream()
                .filter(o -> idempotencyKey.equals(o.getIdempotencyKey()))
                .findFirst();
    }

    public AssetOrder save(AssetOrder order, AssetOrder.AssetOrderStatusHistory historyEvent, AssetOrder.AssetSupplyConfirmation confirmation) {
        checkReady();
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var batch = db.batch();
                batch.set(db.collection(COLLECTION).document(order.getOrderId()), toMap(order));
                if (historyEvent != null) {
                    batch.set(db.collection(HISTORY_COLLECTION).document(historyEvent.getHistoryId()), historyToMap(historyEvent));
                }
                if (confirmation != null) {
                    batch.set(db.collection(CONFIRMATION_COLLECTION).document(confirmation.getConfirmationId()), confirmationToMap(confirmation));
                }
                batch.commit().get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return order;
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to persist asset order atomically: " + e.getMessage(), e);
            }
        }
        memoryOrders.put(order.getOrderId(), order);
        return order;
    }

    public List<AssetOrder> findByField(String farmId, String fieldId, AssetOrderStatus status, int limit) {
        checkReady();
        int max = Math.max(1, Math.min(limit, 500));
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var docs = db.collection(COLLECTION)
                        .whereEqualTo("farmId", farmId)
                        .whereEqualTo("fieldId", fieldId)
                        .get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getDocuments();
                return filterAndSort(docs, status, max);
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to list field asset orders: " + e.getMessage(), e);
            }
        }
        return memoryOrders.values().stream()
                .filter(o -> farmId.equals(o.getFarmId()) && fieldId.equals(o.getFieldId()))
                .filter(o -> status == null || status == o.getStatus())
                .sorted(Comparator.comparing(AssetOrder::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(max)
                .toList();
    }

    public List<AssetOrder> findByFarm(String farmId, AssetOrderStatus status, int limit) {
        checkReady();
        int max = Math.max(1, Math.min(limit, 1000));
        if (firebaseConfig.isInitialized()) {
            try {
                Firestore db = FirestoreClient.getFirestore();
                var docs = db.collection(COLLECTION)
                        .whereEqualTo("farmId", farmId)
                        .get().get(TIMEOUT_SECONDS, TimeUnit.SECONDS).getDocuments();
                return filterAndSort(docs, status, max);
            } catch (Exception e) {
                throw new DatabaseUnavailableException("Failed to list farm asset orders: " + e.getMessage(), e);
            }
        }
        return memoryOrders.values().stream()
                .filter(o -> farmId.equals(o.getFarmId()))
                .filter(o -> status == null || status == o.getStatus())
                .sorted(Comparator.comparing(AssetOrder::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(max)
                .toList();
    }

    private List<AssetOrder> filterAndSort(List<QueryDocumentSnapshot> docs, AssetOrderStatus status, int max) {
        List<AssetOrder> result = new ArrayList<>();
        for (QueryDocumentSnapshot doc : docs) {
            AssetOrder order = fromMap(doc.getData());
            if (order != null && (status == null || status == order.getStatus())) {
                result.add(order);
            }
        }
        result.sort(Comparator.comparing(AssetOrder::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return result.size() > max ? result.subList(0, max) : result;
    }

    private Map<String, Object> toMap(AssetOrder o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("orderId", o.getOrderId());
        m.put("farmId", o.getFarmId());
        m.put("farmName", o.getFarmName());
        m.put("fieldId", o.getFieldId());
        m.put("fieldName", o.getFieldName());
        m.put("farmerId", o.getFarmerId());
        m.put("farmerName", o.getFarmerName());
        m.put("idempotencyKey", o.getIdempotencyKey());
        m.put("priority", o.getPriority() != null ? o.getPriority().name() : AssetOrderPriority.NORMAL.name());
        m.put("requiredDate", o.getRequiredDate());
        m.put("status", o.getStatus() != null ? o.getStatus().name() : AssetOrderStatus.PENDING.name());
        m.put("latestMessage", o.getLatestMessage());
        m.put("suppliedAt", o.getSuppliedAt());
        m.put("createdAt", o.getCreatedAt() != null ? o.getCreatedAt().toString() : Instant.now().toString());
        m.put("updatedAt", o.getUpdatedAt() != null ? o.getUpdatedAt().toString() : Instant.now().toString());
        m.put("version", o.getVersion());
        m.put("items", o.getItems().stream().map(this::itemToMap).toList());
        m.put("history", o.getHistory().stream().map(this::historyToMap).toList());
        m.put("confirmations", o.getConfirmations().stream().map(this::confirmationToMap).toList());
        return m;
    }

    private Map<String, Object> itemToMap(AssetOrder.AssetOrderItem i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("itemId", i.getItemId());
        m.put("assetId", i.getAssetId());
        m.put("assetName", i.getAssetName());
        m.put("categoryId", i.getCategoryId());
        m.put("imageRef", i.getImageRef());
        m.put("unit", i.getUnit());
        m.put("description", i.getDescription());
        m.put("requestedQuantity", i.getRequestedQuantity());
        m.put("approvedQuantity", i.getApprovedQuantity());
        m.put("suppliedQuantity", i.getSuppliedQuantity());
        m.put("receivedQuantity", i.getReceivedQuantity());
        m.put("notReceivedQuantity", i.getNotReceivedQuantity());
        m.put("returnedQuantity", i.getReturnedQuantity());
        return m;
    }

    private Map<String, Object> historyToMap(AssetOrder.AssetOrderStatusHistory h) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("historyId", h.getHistoryId());
        m.put("orderId", h.getOrderId());
        m.put("farmId", h.getFarmId());
        m.put("fieldId", h.getFieldId());
        m.put("fromStatus", h.getFromStatus() != null ? h.getFromStatus().name() : null);
        m.put("toStatus", h.getToStatus() != null ? h.getToStatus().name() : null);
        m.put("message", h.getMessage());
        m.put("actorUid", h.getActorUid());
        m.put("actorRole", h.getActorRole());
        m.put("createdAt", h.getCreatedAt() != null ? h.getCreatedAt().toString() : Instant.now().toString());
        return m;
    }

    private Map<String, Object> confirmationToMap(AssetOrder.AssetSupplyConfirmation c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("confirmationId", c.getConfirmationId());
        m.put("orderId", c.getOrderId());
        m.put("farmId", c.getFarmId());
        m.put("fieldId", c.getFieldId());
        m.put("assetItemId", c.getAssetItemId());
        m.put("assetName", c.getAssetName());
        m.put("status", c.getStatus() != null ? c.getStatus().name() : null);
        m.put("quantity", c.getQuantity());
        m.put("farmerUid", c.getFarmerUid());
        m.put("note", c.getNote());
        m.put("confirmedAt", c.getConfirmedAt() != null ? c.getConfirmedAt().toString() : Instant.now().toString());
        return m;
    }

    @SuppressWarnings("unchecked")
    private AssetOrder fromMap(Map<String, Object> m) {
        if (m == null) return null;
        AssetOrder o = new AssetOrder();
        o.setOrderId(str(m.get("orderId")));
        o.setFarmId(str(m.get("farmId")));
        o.setFarmName(str(m.get("farmName")));
        o.setFieldId(str(m.get("fieldId")));
        o.setFieldName(str(m.get("fieldName")));
        o.setFarmerId(str(m.get("farmerId")));
        o.setFarmerName(str(m.get("farmerName")));
        o.setIdempotencyKey(str(m.get("idempotencyKey")));
        o.setPriority(parseEnum(AssetOrderPriority.class, str(m.get("priority")), AssetOrderPriority.NORMAL));
        o.setRequiredDate(str(m.get("requiredDate")));
        o.setStatus(parseEnum(AssetOrderStatus.class, str(m.get("status")), AssetOrderStatus.PENDING));
        o.setLatestMessage(str(m.get("latestMessage")));
        o.setSuppliedAt(str(m.get("suppliedAt")));
        o.setCreatedAt(parseInstant(m.get("createdAt")));
        o.setUpdatedAt(parseInstant(m.get("updatedAt")));
        o.setVersion(m.get("version") instanceof Number n ? n.intValue() : 1);

        Object rawItems = m.get("items");
        if (rawItems instanceof List<?> list) {
            List<AssetOrder.AssetOrderItem> items = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> im) {
                    Map<String, Object> map = (Map<String, Object>) im;
                    AssetOrder.AssetOrderItem i = new AssetOrder.AssetOrderItem();
                    i.setItemId(str(map.get("itemId")));
                    i.setAssetId(str(map.get("assetId")));
                    i.setAssetName(str(map.get("assetName")));
                    i.setCategoryId(str(map.get("categoryId")));
                    i.setImageRef(str(map.get("imageRef")));
                    i.setUnit(str(map.get("unit")));
                    i.setDescription(str(map.get("description")));
                    i.setRequestedQuantity(dbl(map.get("requestedQuantity")));
                    i.setApprovedQuantity(dbl(map.get("approvedQuantity")));
                    i.setSuppliedQuantity(dbl(map.get("suppliedQuantity")));
                    i.setReceivedQuantity(dbl(map.get("receivedQuantity")));
                    i.setNotReceivedQuantity(dbl(map.get("notReceivedQuantity")));
                    i.setReturnedQuantity(dbl(map.get("returnedQuantity")));
                    items.add(i);
                }
            }
            o.setItems(items);
        }

        Object rawHistory = m.get("history");
        if (rawHistory instanceof List<?> list) {
            List<AssetOrder.AssetOrderStatusHistory> history = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> hm) {
                    Map<String, Object> map = (Map<String, Object>) hm;
                    AssetOrder.AssetOrderStatusHistory h = new AssetOrder.AssetOrderStatusHistory();
                    h.setHistoryId(str(map.get("historyId")));
                    h.setOrderId(str(map.get("orderId")));
                    h.setFarmId(str(map.get("farmId")));
                    h.setFieldId(str(map.get("fieldId")));
                    h.setFromStatus(parseEnum(AssetOrderStatus.class, str(map.get("fromStatus")), null));
                    h.setToStatus(parseEnum(AssetOrderStatus.class, str(map.get("toStatus")), null));
                    h.setMessage(str(map.get("message")));
                    h.setActorUid(str(map.get("actorUid")));
                    h.setActorRole(str(map.get("actorRole")));
                    h.setCreatedAt(parseInstant(map.get("createdAt")));
                    history.add(h);
                }
            }
            o.setHistory(history);
        }

        Object rawConf = m.get("confirmations");
        if (rawConf instanceof List<?> list) {
            List<AssetOrder.AssetSupplyConfirmation> confs = new ArrayList<>();
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> cm) {
                    Map<String, Object> map = (Map<String, Object>) cm;
                    AssetOrder.AssetSupplyConfirmation c = new AssetOrder.AssetSupplyConfirmation();
                    c.setConfirmationId(str(map.get("confirmationId")));
                    c.setOrderId(str(map.get("orderId")));
                    c.setFarmId(str(map.get("farmId")));
                    c.setFieldId(str(map.get("fieldId")));
                    c.setAssetItemId(str(map.get("assetItemId")));
                    c.setAssetName(str(map.get("assetName")));
                    c.setStatus(parseEnum(AssetConfirmationStatus.class, str(map.get("status")), null));
                    c.setQuantity(dbl(map.get("quantity")));
                    c.setFarmerUid(str(map.get("farmerUid")));
                    c.setNote(str(map.get("note")));
                    c.setConfirmedAt(parseInstant(map.get("confirmedAt")));
                    confs.add(c);
                }
            }
            o.setConfirmations(confs);
        }
        return o;
    }

    private static String str(Object o) { return o == null ? null : o.toString(); }
    private static double dbl(Object o) { return o instanceof Number n ? n.doubleValue() : 0.0; }
    private static Instant parseInstant(Object o) {
        if (o == null) return Instant.now();
        try { return Instant.parse(o.toString()); } catch (Exception e) { return Instant.now(); }
    }
    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String v, E fallback) {
        if (v == null || v.isBlank()) return fallback;
        try { return Enum.valueOf(cls, v); } catch (Exception e) { return fallback; }
    }
}
