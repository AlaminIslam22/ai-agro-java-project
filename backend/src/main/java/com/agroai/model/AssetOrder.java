package com.agroai.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public class AssetOrder {
    private String orderId;
    private String farmId;
    private String farmName;
    private String fieldId;
    private String fieldName;
    private String farmerId;
    private String farmerName;
    private String idempotencyKey;
    private AssetOrderPriority priority = AssetOrderPriority.NORMAL;
    private String requiredDate;
    private AssetOrderStatus status = AssetOrderStatus.PENDING;
    private String latestMessage;
    private String suppliedAt;
    private List<AssetOrderItem> items = new ArrayList<>();
    private List<AssetOrderStatusHistory> history = new ArrayList<>();
    private List<AssetSupplyConfirmation> confirmations = new ArrayList<>();
    private Instant createdAt;
    private Instant updatedAt;
    private int version = 1;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getFarmId() { return farmId; }
    public void setFarmId(String farmId) { this.farmId = farmId; }
    public String getFarmName() { return farmName; }
    public void setFarmName(String farmName) { this.farmName = farmName; }
    public String getFieldId() { return fieldId; }
    public void setFieldId(String fieldId) { this.fieldId = fieldId; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getFarmerId() { return farmerId; }
    public void setFarmerId(String farmerId) { this.farmerId = farmerId; }
    public String getFarmerName() { return farmerName; }
    public void setFarmerName(String farmerName) { this.farmerName = farmerName; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public AssetOrderPriority getPriority() { return priority; }
    public void setPriority(AssetOrderPriority priority) { this.priority = priority; }
    public String getRequiredDate() { return requiredDate; }
    public void setRequiredDate(String requiredDate) { this.requiredDate = requiredDate; }
    public AssetOrderStatus getStatus() { return status; }
    public void setStatus(AssetOrderStatus status) { this.status = status; }
    public String getLatestMessage() { return latestMessage; }
    public void setLatestMessage(String latestMessage) { this.latestMessage = latestMessage; }
    public String getSuppliedAt() { return suppliedAt; }
    public void setSuppliedAt(String suppliedAt) { this.suppliedAt = suppliedAt; }
    public List<AssetOrderItem> getItems() { return items; }
    public void setItems(List<AssetOrderItem> items) { this.items = items != null ? items : new ArrayList<>(); }
    public List<AssetOrderStatusHistory> getHistory() { return history; }
    public void setHistory(List<AssetOrderStatusHistory> history) { this.history = history != null ? history : new ArrayList<>(); }
    public List<AssetSupplyConfirmation> getConfirmations() { return confirmations; }
    public void setConfirmations(List<AssetSupplyConfirmation> confirmations) { this.confirmations = confirmations != null ? confirmations : new ArrayList<>(); }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public static class AssetOrderItem {
        private String itemId;
        private String assetId;
        private String assetName;
        private String categoryId;
        private String imageRef;
        private String unit;
        private String description;
        private double requestedQuantity;
        private double approvedQuantity;
        private double suppliedQuantity;
        private double receivedQuantity;
        private double notReceivedQuantity;
        private double returnedQuantity;

        public double getOutstandingQuantity() {
            double outstanding = requestedQuantity - suppliedQuantity;
            return Math.max(0.0, outstanding);
        }

        public String getItemId() { return itemId; }
        public void setItemId(String itemId) { this.itemId = itemId; }
        public String getAssetId() { return assetId; }
        public void setAssetId(String assetId) { this.assetId = assetId; }
        public String getAssetName() { return assetName; }
        public void setAssetName(String assetName) { this.assetName = assetName; }
        public String getCategoryId() { return categoryId; }
        public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
        public String getImageRef() { return imageRef; }
        public void setImageRef(String imageRef) { this.imageRef = imageRef; }
        public String getUnit() { return unit; }
        public void setUnit(String unit) { this.unit = unit; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public double getRequestedQuantity() { return requestedQuantity; }
        public void setRequestedQuantity(double requestedQuantity) { this.requestedQuantity = requestedQuantity; }
        public double getApprovedQuantity() { return approvedQuantity; }
        public void setApprovedQuantity(double approvedQuantity) { this.approvedQuantity = approvedQuantity; }
        public double getSuppliedQuantity() { return suppliedQuantity; }
        public void setSuppliedQuantity(double suppliedQuantity) { this.suppliedQuantity = suppliedQuantity; }
        public double getReceivedQuantity() { return receivedQuantity; }
        public void setReceivedQuantity(double receivedQuantity) { this.receivedQuantity = receivedQuantity; }
        public double getNotReceivedQuantity() { return notReceivedQuantity; }
        public void setNotReceivedQuantity(double notReceivedQuantity) { this.notReceivedQuantity = notReceivedQuantity; }
        public double getReturnedQuantity() { return returnedQuantity; }
        public void setReturnedQuantity(double returnedQuantity) { this.returnedQuantity = returnedQuantity; }
    }

    public static class AssetOrderStatusHistory {
        private String historyId;
        private String orderId;
        private String farmId;
        private String fieldId;
        private AssetOrderStatus fromStatus;
        private AssetOrderStatus toStatus;
        private String message;
        private String actorUid;
        private String actorRole;
        private Instant createdAt;

        public String getHistoryId() { return historyId; }
        public void setHistoryId(String historyId) { this.historyId = historyId; }
        public String getOrderId() { return orderId; }
        public void setOrderId(String orderId) { this.orderId = orderId; }
        public String getFarmId() { return farmId; }
        public void setFarmId(String farmId) { this.farmId = farmId; }
        public String getFieldId() { return fieldId; }
        public void setFieldId(String fieldId) { this.fieldId = fieldId; }
        public AssetOrderStatus getFromStatus() { return fromStatus; }
        public void setFromStatus(AssetOrderStatus fromStatus) { this.fromStatus = fromStatus; }
        public AssetOrderStatus getToStatus() { return toStatus; }
        public void setToStatus(AssetOrderStatus toStatus) { this.toStatus = toStatus; }
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        public String getActorUid() { return actorUid; }
        public void setActorUid(String actorUid) { this.actorUid = actorUid; }
        public String getActorRole() { return actorRole; }
        public void setActorRole(String actorRole) { this.actorRole = actorRole; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    }

    public static class AssetSupplyConfirmation {
        private String confirmationId;
        private String orderId;
        private String farmId;
        private String fieldId;
        private String assetItemId;
        private String assetName;
        private AssetConfirmationStatus status;
        private double quantity;
        private String farmerUid;
        private String note;
        private Instant confirmedAt;

        public String getConfirmationId() { return confirmationId; }
        public void setConfirmationId(String confirmationId) { this.confirmationId = confirmationId; }
        public String getOrderId() { return orderId; }
        public void setOrderId(String orderId) { this.orderId = orderId; }
        public String getFarmId() { return farmId; }
        public void setFarmId(String farmId) { this.farmId = farmId; }
        public String getFieldId() { return fieldId; }
        public void setFieldId(String fieldId) { this.fieldId = fieldId; }
        public String getAssetItemId() { return assetItemId; }
        public void setAssetItemId(String assetItemId) { this.assetItemId = assetItemId; }
        public String getAssetName() { return assetName; }
        public void setAssetName(String assetName) { this.assetName = assetName; }
        public AssetConfirmationStatus getStatus() { return status; }
        public void setStatus(AssetConfirmationStatus status) { this.status = status; }
        public double getQuantity() { return quantity; }
        public void setQuantity(double quantity) { this.quantity = quantity; }
        public String getFarmerUid() { return farmerUid; }
        public void setFarmerUid(String farmerUid) { this.farmerUid = farmerUid; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
        public Instant getConfirmedAt() { return confirmedAt; }
        public void setConfirmedAt(Instant confirmedAt) { this.confirmedAt = confirmedAt; }
    }
}
