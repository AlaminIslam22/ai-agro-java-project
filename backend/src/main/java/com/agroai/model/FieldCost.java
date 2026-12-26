package com.agroai.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Operational field cost entry using BigDecimal for exact decimal financial arithmetic.
 */
public class FieldCost {
    public static final String DEFAULT_CURRENCY = "BDT";

    private String costId;
    private String farmId;
    private String fieldId;
    private String fieldName;
    private String title;
    private String category;
    private BigDecimal amount;
    private String currency = DEFAULT_CURRENCY;
    private String costDate; // ISO yyyy-MM-dd
    private String description;
    private String createdBy;
    private Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;
    private boolean deleted = false;
    private String deletedBy;
    private Instant deletedAt;
    private String deletionReason;
    private int version = 1;
    private List<FieldCostHistory> history = new ArrayList<>();

    public String getCostId() { return costId; }
    public void setCostId(String costId) { this.costId = costId; }
    public String getFarmId() { return farmId; }
    public void setFarmId(String farmId) { this.farmId = farmId; }
    public String getFieldId() { return fieldId; }
    public void setFieldId(String fieldId) { this.fieldId = fieldId; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getCostDate() { return costDate; }
    public void setCostDate(String costDate) { this.costDate = costDate; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public boolean isDeleted() { return deleted; }
    public void setDeleted(boolean deleted) { this.deleted = deleted; }
    public String getDeletedBy() { return deletedBy; }
    public void setDeletedBy(String deletedBy) { this.deletedBy = deletedBy; }
    public Instant getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    public String getDeletionReason() { return deletionReason; }
    public void setDeletionReason(String deletionReason) { this.deletionReason = deletionReason; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public List<FieldCostHistory> getHistory() { return history; }
    public void setHistory(List<FieldCostHistory> history) { this.history = history != null ? history : new ArrayList<>(); }

    public static class FieldCostHistory {
        private String historyId;
        private String costId;
        private String farmId;
        private String fieldId;
        private String eventType; // CREATED, UPDATED, SOFT_DELETED
        private BigDecimal previousAmount;
        private BigDecimal newAmount;
        private String previousCategory;
        private String newCategory;
        private String note;
        private String actorUid;
        private Instant createdAt;

        public String getHistoryId() { return historyId; }
        public void setHistoryId(String historyId) { this.historyId = historyId; }
        public String getCostId() { return costId; }
        public void setCostId(String costId) { this.costId = costId; }
        public String getFarmId() { return farmId; }
        public void setFarmId(String farmId) { this.farmId = farmId; }
        public String getFieldId() { return fieldId; }
        public void setFieldId(String fieldId) { this.fieldId = fieldId; }
        public String getEventType() { return eventType; }
        public void setEventType(String eventType) { this.eventType = eventType; }
        public BigDecimal getPreviousAmount() { return previousAmount; }
        public void setPreviousAmount(BigDecimal previousAmount) { this.previousAmount = previousAmount; }
        public BigDecimal getNewAmount() { return newAmount; }
        public void setNewAmount(BigDecimal newAmount) { this.newAmount = newAmount; }
        public String getPreviousCategory() { return previousCategory; }
        public void setPreviousCategory(String previousCategory) { this.previousCategory = previousCategory; }
        public String getNewCategory() { return newCategory; }
        public void setNewCategory(String newCategory) { this.newCategory = newCategory; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
        public String getActorUid() { return actorUid; }
        public void setActorUid(String actorUid) { this.actorUid = actorUid; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    }
}
