package com.agroai.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class AnnualFarmAudit {
    public enum AuditStatus {
        DRAFT,
        FINALIZED,
        REOPENED,
        AMENDED
    }

    private String auditId;
    private String farmId;
    private String farmName;
    private int reportingYear;
    private String reportingPeriodStart; // yyyy-MM-dd
    private String reportingPeriodEnd;   // yyyy-MM-dd
    private String periodBasis = "CALENDAR_YEAR";
    private AuditStatus status = AuditStatus.DRAFT;
    private int version = 1;
    private String previousAuditId;
    private String amendmentReason;
    private String reopenReason;
    private Instant generatedAt;
    private String generatedBy;
    private Instant finalizedAt;
    private String finalizedBy;
    private int fieldCount;
    private int orderCount;
    private double totalRequestedQuantity;
    private double totalApprovedQuantity;
    private double totalSuppliedQuantity;
    private double totalReceivedQuantity;
    private double totalNotReceivedQuantity;
    private double totalReturnedQuantity;
    private double totalOutstandingQuantity;
    private BigDecimal totalOperationalCost = BigDecimal.ZERO;
    private String currency = FieldCost.DEFAULT_CURRENCY;
    private List<String> sourceOrderIds = new ArrayList<>();
    private List<String> sourceCostIds = new ArrayList<>();
    private List<FieldSnapshot> fieldSnapshots = new ArrayList<>();
    private String calculationNote = "Operational costs include only non-deleted recorded FieldCost transactions. Asset requests are tracked by quantity and are never treated as expenses unless separately recorded as a FieldCost.";

    public String getAuditId() { return auditId; }
    public void setAuditId(String auditId) { this.auditId = auditId; }
    public String getFarmId() { return farmId; }
    public void setFarmId(String farmId) { this.farmId = farmId; }
    public String getFarmName() { return farmName; }
    public void setFarmName(String farmName) { this.farmName = farmName; }
    public int getReportingYear() { return reportingYear; }
    public void setReportingYear(int reportingYear) { this.reportingYear = reportingYear; }
    public String getReportingPeriodStart() { return reportingPeriodStart; }
    public void setReportingPeriodStart(String reportingPeriodStart) { this.reportingPeriodStart = reportingPeriodStart; }
    public String getReportingPeriodEnd() { return reportingPeriodEnd; }
    public void setReportingPeriodEnd(String reportingPeriodEnd) { this.reportingPeriodEnd = reportingPeriodEnd; }
    public String getPeriodBasis() { return periodBasis; }
    public void setPeriodBasis(String periodBasis) { this.periodBasis = periodBasis; }
    public AuditStatus getStatus() { return status; }
    public void setStatus(AuditStatus status) { this.status = status; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public String getPreviousAuditId() { return previousAuditId; }
    public void setPreviousAuditId(String previousAuditId) { this.previousAuditId = previousAuditId; }
    public String getAmendmentReason() { return amendmentReason; }
    public void setAmendmentReason(String amendmentReason) { this.amendmentReason = amendmentReason; }
    public String getReopenReason() { return reopenReason; }
    public void setReopenReason(String reopenReason) { this.reopenReason = reopenReason; }
    public Instant getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(Instant generatedAt) { this.generatedAt = generatedAt; }
    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }
    public Instant getFinalizedAt() { return finalizedAt; }
    public void setFinalizedAt(Instant finalizedAt) { this.finalizedAt = finalizedAt; }
    public String getFinalizedBy() { return finalizedBy; }
    public void setFinalizedBy(String finalizedBy) { this.finalizedBy = finalizedBy; }
    public int getFieldCount() { return fieldCount; }
    public void setFieldCount(int fieldCount) { this.fieldCount = fieldCount; }
    public int getOrderCount() { return orderCount; }
    public void setOrderCount(int orderCount) { this.orderCount = orderCount; }
    public double getTotalRequestedQuantity() { return totalRequestedQuantity; }
    public void setTotalRequestedQuantity(double totalRequestedQuantity) { this.totalRequestedQuantity = totalRequestedQuantity; }
    public double getTotalApprovedQuantity() { return totalApprovedQuantity; }
    public void setTotalApprovedQuantity(double totalApprovedQuantity) { this.totalApprovedQuantity = totalApprovedQuantity; }
    public double getTotalSuppliedQuantity() { return totalSuppliedQuantity; }
    public void setTotalSuppliedQuantity(double totalSuppliedQuantity) { this.totalSuppliedQuantity = totalSuppliedQuantity; }
    public double getTotalReceivedQuantity() { return totalReceivedQuantity; }
    public void setTotalReceivedQuantity(double totalReceivedQuantity) { this.totalReceivedQuantity = totalReceivedQuantity; }
    public double getTotalNotReceivedQuantity() { return totalNotReceivedQuantity; }
    public void setTotalNotReceivedQuantity(double totalNotReceivedQuantity) { this.totalNotReceivedQuantity = totalNotReceivedQuantity; }
    public double getTotalReturnedQuantity() { return totalReturnedQuantity; }
    public void setTotalReturnedQuantity(double totalReturnedQuantity) { this.totalReturnedQuantity = totalReturnedQuantity; }
    public double getTotalOutstandingQuantity() { return totalOutstandingQuantity; }
    public void setTotalOutstandingQuantity(double totalOutstandingQuantity) { this.totalOutstandingQuantity = totalOutstandingQuantity; }
    public BigDecimal getTotalOperationalCost() { return totalOperationalCost; }
    public void setTotalOperationalCost(BigDecimal totalOperationalCost) { this.totalOperationalCost = totalOperationalCost; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public List<String> getSourceOrderIds() { return sourceOrderIds; }
    public void setSourceOrderIds(List<String> sourceOrderIds) { this.sourceOrderIds = sourceOrderIds != null ? sourceOrderIds : new ArrayList<>(); }
    public List<String> getSourceCostIds() { return sourceCostIds; }
    public void setSourceCostIds(List<String> sourceCostIds) { this.sourceCostIds = sourceCostIds != null ? sourceCostIds : new ArrayList<>(); }
    public List<FieldSnapshot> getFieldSnapshots() { return fieldSnapshots; }
    public void setFieldSnapshots(List<FieldSnapshot> fieldSnapshots) { this.fieldSnapshots = fieldSnapshots != null ? fieldSnapshots : new ArrayList<>(); }
    public String getCalculationNote() { return calculationNote; }
    public void setCalculationNote(String calculationNote) { this.calculationNote = calculationNote; }

    public static class FieldSnapshot {
        private String fieldId;
        private String fieldName;
        private int orderCount;
        private double requestedQuantity;
        private double approvedQuantity;
        private double suppliedQuantity;
        private double receivedQuantity;
        private double notReceivedQuantity;
        private double returnedQuantity;
        private double outstandingQuantity;
        private BigDecimal totalCost = BigDecimal.ZERO;
        private Map<String, BigDecimal> categoryTotals = new LinkedHashMap<>();
        private Map<String, BigDecimal> monthlyTotals = new LinkedHashMap<>();
        private List<String> orderIds = new ArrayList<>();
        private List<String> costIds = new ArrayList<>();

        public String getFieldId() { return fieldId; }
        public void setFieldId(String fieldId) { this.fieldId = fieldId; }
        public String getFieldName() { return fieldName; }
        public void setFieldName(String fieldName) { this.fieldName = fieldName; }
        public int getOrderCount() { return orderCount; }
        public void setOrderCount(int orderCount) { this.orderCount = orderCount; }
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
        public double getOutstandingQuantity() { return outstandingQuantity; }
        public void setOutstandingQuantity(double outstandingQuantity) { this.outstandingQuantity = outstandingQuantity; }
        public BigDecimal getTotalCost() { return totalCost; }
        public void setTotalCost(BigDecimal totalCost) { this.totalCost = totalCost; }
        public Map<String, BigDecimal> getCategoryTotals() { return categoryTotals; }
        public void setCategoryTotals(Map<String, BigDecimal> categoryTotals) { this.categoryTotals = categoryTotals != null ? categoryTotals : new LinkedHashMap<>(); }
        public Map<String, BigDecimal> getMonthlyTotals() { return monthlyTotals; }
        public void setMonthlyTotals(Map<String, BigDecimal> monthlyTotals) { this.monthlyTotals = monthlyTotals != null ? monthlyTotals : new LinkedHashMap<>(); }
        public List<String> getOrderIds() { return orderIds; }
        public void setOrderIds(List<String> orderIds) { this.orderIds = orderIds != null ? orderIds : new ArrayList<>(); }
        public List<String> getCostIds() { return costIds; }
        public void setCostIds(List<String> costIds) { this.costIds = costIds != null ? costIds : new ArrayList<>(); }
    }
}
