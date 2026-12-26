package com.agroai.service;

import com.agroai.exception.FarmNotFoundException;
import com.agroai.exception.InvalidStateTransitionException;
import com.agroai.model.AnnualFarmAudit;
import com.agroai.model.AssetOrder;
import com.agroai.model.AssetOrderStatus;
import com.agroai.model.Farm;
import com.agroai.model.FarmMembership;
import com.agroai.model.FarmRole;
import com.agroai.model.Field;
import com.agroai.model.FieldCost;
import com.agroai.model.MembershipStatus;
import com.agroai.repository.AnnualFarmAuditRepository;
import com.agroai.repository.AssetOrderRepository;
import com.agroai.repository.FarmMembershipRepository;
import com.agroai.repository.FarmRepository;
import com.agroai.repository.FieldAssignmentRepository;
import com.agroai.repository.FieldCostRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.security.FirebaseUserDetails;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class AnnualFarmAuditService {

    private final AnnualFarmAuditRepository auditRepository;
    private final FarmRepository farmRepository;
    private final FieldRepository fieldRepository;
    private final AssetOrderRepository orderRepository;
    private final FieldCostRepository costRepository;
    private final FarmMembershipRepository membershipRepository;
    private final FieldAssignmentRepository assignmentRepository;

    public AnnualFarmAuditService(
            AnnualFarmAuditRepository auditRepository,
            FarmRepository farmRepository,
            FieldRepository fieldRepository,
            AssetOrderRepository orderRepository,
            FieldCostRepository costRepository,
            FarmMembershipRepository membershipRepository,
            FieldAssignmentRepository assignmentRepository
    ) {
        this.auditRepository = auditRepository;
        this.farmRepository = farmRepository;
        this.fieldRepository = fieldRepository;
        this.orderRepository = orderRepository;
        this.costRepository = costRepository;
        this.membershipRepository = membershipRepository;
        this.assignmentRepository = assignmentRepository;
    }

    public List<AnnualFarmAudit> listAudits(String farmId, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireCanViewAudit(farmId, user);
        return auditRepository.findByFarm(farmId);
    }

    public AnnualFarmAudit getAudit(String farmId, String auditId, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireCanViewAudit(farmId, user);
        return auditRepository.findById(auditId)
                .filter(a -> farmId.equals(a.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Annual audit report not found: " + auditId));
    }

    public AnnualFarmAudit generateDraft(String farmId, int reportingYear, FirebaseUserDetails user) {
        Farm farm = requireFarm(farmId);
        requireOwner(farmId, user);
        validateYear(reportingYear);

        List<AnnualFarmAudit> existing = auditRepository.findByFarm(farmId).stream()
                .filter(a -> a.getReportingYear() == reportingYear)
                .toList();

        int nextVersion = existing.stream().mapToInt(AnnualFarmAudit::getVersion).max().orElse(0) + 1;
        AnnualFarmAudit draft = buildSnapshot(farm, reportingYear, nextVersion, null, null, user.getUid(), AnnualFarmAudit.AuditStatus.DRAFT);
        return auditRepository.save(draft);
    }

    public AnnualFarmAudit finalizeAudit(String farmId, String auditId, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireOwner(farmId, user);

        AnnualFarmAudit audit = auditRepository.findById(auditId)
                .filter(a -> farmId.equals(a.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Annual audit report not found: " + auditId));

        if (audit.getStatus() == AnnualFarmAudit.AuditStatus.FINALIZED) {
            return audit;
        }
        if (audit.getStatus() != AnnualFarmAudit.AuditStatus.DRAFT && audit.getStatus() != AnnualFarmAudit.AuditStatus.REOPENED) {
            throw new InvalidStateTransitionException("Only DRAFT or REOPENED reports can be finalized.");
        }

        audit.setStatus(AnnualFarmAudit.AuditStatus.FINALIZED);
        audit.setFinalizedAt(Instant.now());
        audit.setFinalizedBy(user.getUid());
        return auditRepository.save(audit);
    }

    public AnnualFarmAudit reopenAudit(String farmId, String auditId, String reason, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireOwner(farmId, user);

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A reason is required to reopen a finalized audit report.");
        }

        AnnualFarmAudit audit = auditRepository.findById(auditId)
                .filter(a -> farmId.equals(a.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Annual audit report not found: " + auditId));

        if (audit.getStatus() != AnnualFarmAudit.AuditStatus.FINALIZED) {
            throw new InvalidStateTransitionException("Only FINALIZED reports can be reopened.");
        }

        audit.setStatus(AnnualFarmAudit.AuditStatus.REOPENED);
        audit.setReopenReason(reason.trim());
        return auditRepository.save(audit);
    }

    public AnnualFarmAudit amendAudit(String farmId, String auditId, String reason, FirebaseUserDetails user) {
        Farm farm = requireFarm(farmId);
        requireOwner(farmId, user);

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("An amendment reason is required.");
        }

        AnnualFarmAudit previous = auditRepository.findById(auditId)
                .filter(a -> farmId.equals(a.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Annual audit report not found: " + auditId));

        int maxVersion = auditRepository.findByFarm(farmId).stream()
                .filter(a -> a.getReportingYear() == previous.getReportingYear())
                .mapToInt(AnnualFarmAudit::getVersion).max().orElse(previous.getVersion());

        // Preserve previous finalized snapshot permanently; create a NEW versioned snapshot.
        AnnualFarmAudit amended = buildSnapshot(
                farm,
                previous.getReportingYear(),
                maxVersion + 1,
                previous.getAuditId(),
                reason.trim(),
                user.getUid(),
                AnnualFarmAudit.AuditStatus.AMENDED
        );
        return auditRepository.save(amended);
    }

    private AnnualFarmAudit buildSnapshot(
            Farm farm,
            int year,
            int version,
            String previousAuditId,
            String amendmentReason,
            String actorUid,
            AnnualFarmAudit.AuditStatus status
    ) {
        String farmId = farm.getFarmId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year, 12, 31);

        List<Field> fields = fieldRepository.findByFarmId(farmId);
        Map<String, AnnualFarmAudit.FieldSnapshot> snapMap = new LinkedHashMap<>();
        for (Field f : fields) {
            AnnualFarmAudit.FieldSnapshot s = new AnnualFarmAudit.FieldSnapshot();
            s.setFieldId(f.getFieldId());
            s.setFieldName(f.getName());
            snapMap.put(f.getFieldId(), s);
        }

        List<AssetOrder> orders = orderRepository.findByFarm(farmId, null, 1000);
        List<String> sourceOrderIds = new ArrayList<>();
        int orderCount = 0;
        double totalReq = 0, totalAppr = 0, totalSup = 0, totalRec = 0, totalNotRec = 0, totalRet = 0, totalOut = 0;

        for (AssetOrder o : orders) {
            LocalDate orderDate = o.getCreatedAt() != null
                    ? o.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate()
                    : null;
            if (orderDate == null || orderDate.isBefore(start) || orderDate.isAfter(end)) continue;

            sourceOrderIds.add(o.getOrderId());
            orderCount++;
            AnnualFarmAudit.FieldSnapshot fs = snapMap.computeIfAbsent(o.getFieldId(), id -> {
                AnnualFarmAudit.FieldSnapshot s = new AnnualFarmAudit.FieldSnapshot();
                s.setFieldId(id);
                s.setFieldName(o.getFieldName() != null ? o.getFieldName() : id);
                return s;
            });
            fs.setOrderCount(fs.getOrderCount() + 1);
            fs.getOrderIds().add(o.getOrderId());

            boolean isCancelled = o.getStatus() == AssetOrderStatus.CANCELLED;
            boolean isRejected = o.getStatus() == AssetOrderStatus.REJECTED;

            for (AssetOrder.AssetOrderItem item : o.getItems()) {
                double req = item.getRequestedQuantity();
                double appr = (isCancelled || isRejected) ? 0 : item.getApprovedQuantity();
                double sup = (isCancelled || isRejected) ? 0 : item.getSuppliedQuantity();
                double rec = (isCancelled || isRejected) ? 0 : item.getReceivedQuantity();
                double notRec = (isCancelled || isRejected) ? 0 : item.getNotReceivedQuantity();
                double ret = item.getReturnedQuantity();
                double out = (isCancelled || isRejected) ? 0 : Math.max(0, req - sup);

                fs.setRequestedQuantity(fs.getRequestedQuantity() + req);
                fs.setApprovedQuantity(fs.getApprovedQuantity() + appr);
                fs.setSuppliedQuantity(fs.getSuppliedQuantity() + sup);
                fs.setReceivedQuantity(fs.getReceivedQuantity() + rec);
                fs.setNotReceivedQuantity(fs.getNotReceivedQuantity() + notRec);
                fs.setReturnedQuantity(fs.getReturnedQuantity() + ret);
                fs.setOutstandingQuantity(fs.getOutstandingQuantity() + out);

                totalReq += req;
                totalAppr += appr;
                totalSup += sup;
                totalRec += rec;
                totalNotRec += notRec;
                totalRet += ret;
                totalOut += out;
            }
        }

        List<FieldCost> costs = costRepository.findByFarm(farmId, false);
        List<String> sourceCostIds = new ArrayList<>();
        BigDecimal totalCost = BigDecimal.ZERO;

        for (FieldCost c : costs) {
            LocalDate costDate = parseDateSafe(c.getCostDate());
            if (costDate == null || costDate.isBefore(start) || costDate.isAfter(end)) continue;

            BigDecimal amt = c.getAmount() != null ? c.getAmount() : BigDecimal.ZERO;
            sourceCostIds.add(c.getCostId());
            totalCost = totalCost.add(amt);

            AnnualFarmAudit.FieldSnapshot fs = snapMap.computeIfAbsent(c.getFieldId(), id -> {
                AnnualFarmAudit.FieldSnapshot s = new AnnualFarmAudit.FieldSnapshot();
                s.setFieldId(id);
                s.setFieldName(c.getFieldName() != null ? c.getFieldName() : id);
                return s;
            });
            fs.getCostIds().add(c.getCostId());
            fs.setTotalCost(fs.getTotalCost().add(amt));
            String cat = c.getCategory() != null ? c.getCategory() : "Other";
            Map<String, BigDecimal> catMap = new TreeMap<>(fs.getCategoryTotals());
            catMap.merge(cat, amt, BigDecimal::add);
            fs.setCategoryTotals(catMap);

            String mKey = String.format("%04d-%02d", costDate.getYear(), costDate.getMonthValue());
            Map<String, BigDecimal> mMap = new TreeMap<>(fs.getMonthlyTotals());
            mMap.merge(mKey, amt, BigDecimal::add);
            fs.setMonthlyTotals(mMap);
        }

        // Normalize decimal scales
        snapMap.values().forEach(fs -> fs.setTotalCost(fs.getTotalCost().setScale(2, RoundingMode.HALF_UP)));

        AnnualFarmAudit audit = new AnnualFarmAudit();
        audit.setAuditId("audit-" + farmId + "-" + year + "-v" + version);
        audit.setFarmId(farmId);
        audit.setFarmName(farm.getName());
        audit.setReportingYear(year);
        audit.setReportingPeriodStart(start.toString());
        audit.setReportingPeriodEnd(end.toString());
        audit.setPeriodBasis("CALENDAR_YEAR_UTC");
        audit.setStatus(status);
        audit.setVersion(version);
        audit.setPreviousAuditId(previousAuditId);
        audit.setAmendmentReason(amendmentReason);
        audit.setGeneratedAt(Instant.now());
        audit.setGeneratedBy(actorUid);
        audit.setFieldCount(snapMap.size());
        audit.setOrderCount(orderCount);
        audit.setTotalRequestedQuantity(totalReq);
        audit.setTotalApprovedQuantity(totalAppr);
        audit.setTotalSuppliedQuantity(totalSup);
        audit.setTotalReceivedQuantity(totalRec);
        audit.setTotalNotReceivedQuantity(totalNotRec);
        audit.setTotalReturnedQuantity(totalRet);
        audit.setTotalOutstandingQuantity(totalOut);
        audit.setTotalOperationalCost(totalCost.setScale(2, RoundingMode.HALF_UP));
        audit.setCurrency(FieldCost.DEFAULT_CURRENCY);
        audit.setSourceOrderIds(sourceOrderIds);
        audit.setSourceCostIds(sourceCostIds);
        audit.setFieldSnapshots(new ArrayList<>(snapMap.values()));
        return audit;
    }

    private void validateYear(int year) {
        if (year < 2000 || year > 2100) {
            throw new IllegalArgumentException("Reporting year must be between 2000 and 2100.");
        }
    }

    private LocalDate parseDateSafe(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim().length() > 10 ? s.trim().substring(0, 10) : s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private Farm requireFarm(String farmId) {
        return farmRepository.findById(farmId).orElseThrow(() -> new FarmNotFoundException("Farm not found: " + farmId));
    }

    private void requireOwner(String farmId, FirebaseUserDetails user) {
        FarmMembership m = membershipRepository.findMembership(farmId, user.getUid())
                .filter(mem -> mem.getStatus() == MembershipStatus.ACTIVE)
                .orElse(null);
        if (m == null || m.getRole() != FarmRole.OWNER) {
            throw new AccessDeniedException("Only active farm OWNER can manage annual audit reports.");
        }
    }

    private void requireCanViewAudit(String farmId, FirebaseUserDetails user) {
        FarmMembership m = membershipRepository.findMembership(farmId, user.getUid())
                .filter(mem -> mem.getStatus() == MembershipStatus.ACTIVE)
                .orElse(null);
        if (m != null) return;
        boolean assigned = assignmentRepository.findActiveAssignmentsByFarmer(user.getUid()).stream()
                .anyMatch(a -> farmId.equals(a.getFarmId()));
        if (assigned) return;
        throw new AccessDeniedException("You do not have access to this farm's annual audit reports.");
    }
}
