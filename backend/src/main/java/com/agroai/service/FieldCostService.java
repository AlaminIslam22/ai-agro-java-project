package com.agroai.service;

import com.agroai.exception.FarmNotFoundException;
import com.agroai.exception.FieldNotFoundException;
import com.agroai.model.AssignmentStatus;
import com.agroai.model.FarmMembership;
import com.agroai.model.FarmRole;
import com.agroai.model.Field;
import com.agroai.model.FieldAssignment;
import com.agroai.model.FieldCost;
import com.agroai.model.MembershipStatus;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

@Service
public class FieldCostService {

    public static final Set<String> VALID_CATEGORIES = Set.of(
            "Seeds", "Fertilizers", "Pesticides", "Labor", "Irrigation",
            "Machinery", "Transportation", "Land Preparation", "Maintenance", "Other"
    );

    private final FieldCostRepository costRepository;
    private final FarmRepository farmRepository;
    private final FieldRepository fieldRepository;
    private final FarmMembershipRepository membershipRepository;
    private final FieldAssignmentRepository assignmentRepository;

    public FieldCostService(
            FieldCostRepository costRepository,
            FarmRepository farmRepository,
            FieldRepository fieldRepository,
            FarmMembershipRepository membershipRepository,
            FieldAssignmentRepository assignmentRepository
    ) {
        this.costRepository = costRepository;
        this.farmRepository = farmRepository;
        this.fieldRepository = fieldRepository;
        this.membershipRepository = membershipRepository;
        this.assignmentRepository = assignmentRepository;
    }

    public FieldCost createCost(String farmId, String fieldId, CostInput cmd, FirebaseUserDetails user) {
        requireFarm(farmId);
        Field field = requireFieldBelongsToFarm(farmId, fieldId);
        requireCanWriteCost(farmId, fieldId, user);
        validateInput(cmd);

        Instant now = Instant.now();
        FieldCost cost = new FieldCost();
        cost.setCostId("cost-" + UUID.randomUUID().toString().substring(0, 8));
        cost.setFarmId(farmId);
        cost.setFieldId(fieldId);
        cost.setFieldName(field.getName());
        cost.setTitle(cmd.title().trim());
        cost.setCategory(normalizeCategory(cmd.category()));
        cost.setAmount(cmd.amount().setScale(2, RoundingMode.HALF_UP));
        cost.setCurrency(normalizeCurrency(cmd.currency()));
        cost.setCostDate(cmd.costDate().trim());
        cost.setDescription(cmd.description() != null ? cmd.description().trim() : null);
        cost.setCreatedBy(user.getUid());
        cost.setCreatedAt(now);
        cost.setUpdatedBy(user.getUid());
        cost.setUpdatedAt(now);
        cost.setDeleted(false);
        cost.setVersion(1);

        FieldCost.FieldCostHistory event = new FieldCost.FieldCostHistory();
        event.setHistoryId("fch-" + UUID.randomUUID());
        event.setCostId(cost.getCostId());
        event.setFarmId(farmId);
        event.setFieldId(fieldId);
        event.setEventType("CREATED");
        event.setNewAmount(cost.getAmount());
        event.setNewCategory(cost.getCategory());
        event.setNote(cost.getTitle());
        event.setActorUid(user.getUid());
        event.setCreatedAt(now);
        cost.getHistory().add(event);

        return costRepository.save(cost, event);
    }

    public FieldCost updateCost(String farmId, String fieldId, String costId, CostInput cmd, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireCanWriteCost(farmId, fieldId, user);
        validateInput(cmd);

        FieldCost existing = costRepository.findById(costId)
                .filter(c -> farmId.equals(c.getFarmId()) && fieldId.equals(c.getFieldId()))
                .orElseThrow(() -> new IllegalArgumentException("Cost record not found in field: " + costId));
        if (existing.isDeleted()) {
            throw new IllegalArgumentException("Cannot edit a deleted cost record.");
        }

        BigDecimal prevAmount = existing.getAmount();
        String prevCategory = existing.getCategory();
        Instant now = Instant.now();

        existing.setTitle(cmd.title().trim());
        existing.setCategory(normalizeCategory(cmd.category()));
        existing.setAmount(cmd.amount().setScale(2, RoundingMode.HALF_UP));
        existing.setCurrency(normalizeCurrency(cmd.currency()));
        existing.setCostDate(cmd.costDate().trim());
        existing.setDescription(cmd.description() != null ? cmd.description().trim() : null);
        existing.setUpdatedBy(user.getUid());
        existing.setUpdatedAt(now);
        existing.setVersion(existing.getVersion() + 1);

        FieldCost.FieldCostHistory event = new FieldCost.FieldCostHistory();
        event.setHistoryId("fch-" + UUID.randomUUID());
        event.setCostId(existing.getCostId());
        event.setFarmId(farmId);
        event.setFieldId(fieldId);
        event.setEventType("UPDATED");
        event.setPreviousAmount(prevAmount);
        event.setNewAmount(existing.getAmount());
        event.setPreviousCategory(prevCategory);
        event.setNewCategory(existing.getCategory());
        event.setNote("Updated cost entry: " + existing.getTitle());
        event.setActorUid(user.getUid());
        event.setCreatedAt(now);
        existing.getHistory().add(event);

        return costRepository.save(existing, event);
    }

    public FieldCost softDeleteCost(String farmId, String fieldId, String costId, String reason, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireCanWriteCost(farmId, fieldId, user);

        FieldCost existing = costRepository.findById(costId)
                .filter(c -> farmId.equals(c.getFarmId()) && fieldId.equals(c.getFieldId()))
                .orElseThrow(() -> new IllegalArgumentException("Cost record not found in field: " + costId));
        if (existing.isDeleted()) {
            return existing;
        }

        Instant now = Instant.now();
        existing.setDeleted(true);
        existing.setDeletedBy(user.getUid());
        existing.setDeletedAt(now);
        existing.setDeletionReason(reason != null && !reason.isBlank() ? reason.trim() : "Removed by user");
        existing.setUpdatedBy(user.getUid());
        existing.setUpdatedAt(now);
        existing.setVersion(existing.getVersion() + 1);

        FieldCost.FieldCostHistory event = new FieldCost.FieldCostHistory();
        event.setHistoryId("fch-" + UUID.randomUUID());
        event.setCostId(existing.getCostId());
        event.setFarmId(farmId);
        event.setFieldId(fieldId);
        event.setEventType("SOFT_DELETED");
        event.setPreviousAmount(existing.getAmount());
        event.setNewAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        event.setPreviousCategory(existing.getCategory());
        event.setNote(existing.getDeletionReason());
        event.setActorUid(user.getUid());
        event.setCreatedAt(now);
        existing.getHistory().add(event);

        return costRepository.save(existing, event);
    }

    public List<FieldCost> listFieldCosts(
            String farmId,
            String fieldId,
            String category,
            Integer year,
            Integer month,
            String query,
            boolean includeDeleted,
            FirebaseUserDetails user
    ) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireCanReadField(farmId, fieldId, user);

        String cat = category == null ? "" : category.trim().toLowerCase(Locale.ROOT);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);

        return costRepository.findByField(farmId, fieldId, includeDeleted).stream()
                .filter(c -> cat.isEmpty() || (c.getCategory() != null && c.getCategory().toLowerCase(Locale.ROOT).equals(cat)))
                .filter(c -> {
                    if (year == null && month == null) return true;
                    LocalDate d = parseDateSafe(c.getCostDate());
                    if (d == null) return false;
                    if (year != null && d.getYear() != year) return false;
                    return month == null || d.getMonthValue() == month;
                })
                .filter(c -> q.isEmpty()
                        || (c.getTitle() != null && c.getTitle().toLowerCase(Locale.ROOT).contains(q))
                        || (c.getDescription() != null && c.getDescription().toLowerCase(Locale.ROOT).contains(q))
                        || (c.getCategory() != null && c.getCategory().toLowerCase(Locale.ROOT).contains(q)))
                .toList();
    }

    public CostSummary getFieldSummary(String farmId, String fieldId, Integer year, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireCanReadField(farmId, fieldId, user);

        List<FieldCost> allActive = costRepository.findByField(farmId, fieldId, false);
        LocalDate todayUtc = LocalDate.now(java.time.ZoneOffset.UTC);
        int currentMonth = todayUtc.getMonthValue();
        int currentYear = todayUtc.getYear();

        BigDecimal total = BigDecimal.ZERO;
        BigDecimal currentMonthTotal = BigDecimal.ZERO;
        Map<String, BigDecimal> byCategory = new TreeMap<>();
        Map<String, BigDecimal> byMonth = new TreeMap<>();
        Map<String, BigDecimal> byYear = new TreeMap<>();
        int count = 0;

        for (FieldCost c : allActive) {
            LocalDate d = parseDateSafe(c.getCostDate());
            BigDecimal amt = c.getAmount() != null ? c.getAmount() : BigDecimal.ZERO;
            if (d != null) {
                String yKey = String.valueOf(d.getYear());
                byYear.merge(yKey, amt, BigDecimal::add);
                if (d.getYear() == currentYear && d.getMonthValue() == currentMonth) {
                    currentMonthTotal = currentMonthTotal.add(amt);
                }
            }
            if (year != null && (d == null || d.getYear() != year)) {
                continue;
            }
            total = total.add(amt);
            count++;
            String cat = c.getCategory() != null ? c.getCategory() : "Other";
            byCategory.merge(cat, amt, BigDecimal::add);
            if (d != null) {
                String mKey = String.format("%04d-%02d", d.getYear(), d.getMonthValue());
                byMonth.merge(mKey, amt, BigDecimal::add);
            }
        }

        return new CostSummary(
                farmId,
                fieldId,
                FieldCost.DEFAULT_CURRENCY,
                total.setScale(2, RoundingMode.HALF_UP),
                currentMonthTotal.setScale(2, RoundingMode.HALF_UP),
                count,
                scaleMap(byCategory),
                scaleMap(byMonth),
                scaleMap(byYear)
        );
    }

    public List<FieldCostComparisonItem> getFarmCostComparison(String farmId, Integer year, FirebaseUserDetails user) {
        requireFarm(farmId);
        if (findActiveMembership(farmId, user.getUid()) == null) {
            throw new AccessDeniedException("Active farm membership required for farm cost comparison.");
        }
        List<FieldCost> costs = costRepository.findByFarm(farmId, false);
        Map<String, BigDecimal> totals = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        Map<String, Integer> counts = new LinkedHashMap<>();

        for (FieldCost c : costs) {
            LocalDate d = parseDateSafe(c.getCostDate());
            if (year != null && (d == null || d.getYear() != year)) continue;
            totals.merge(c.getFieldId(), c.getAmount() != null ? c.getAmount() : BigDecimal.ZERO, BigDecimal::add);
            counts.merge(c.getFieldId(), 1, Integer::sum);
            names.putIfAbsent(c.getFieldId(), c.getFieldName() != null ? c.getFieldName() : c.getFieldId());
        }

        return totals.entrySet().stream()
                .map(e -> new FieldCostComparisonItem(
                        e.getKey(),
                        names.getOrDefault(e.getKey(), e.getKey()),
                        e.getValue().setScale(2, RoundingMode.HALF_UP),
                        counts.getOrDefault(e.getKey(), 0),
                        FieldCost.DEFAULT_CURRENCY
                ))
                .toList();
    }

    private Map<String, BigDecimal> scaleMap(Map<String, BigDecimal> in) {
        Map<String, BigDecimal> out = new LinkedHashMap<>();
        in.forEach((k, v) -> out.put(k, v.setScale(2, RoundingMode.HALF_UP)));
        return out;
    }

    private void validateInput(CostInput cmd) {
        if (cmd == null) throw new IllegalArgumentException("Cost payload is required.");
        if (cmd.title() == null || cmd.title().isBlank()) throw new IllegalArgumentException("Title is required.");
        if (cmd.amount() == null || cmd.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero.");
        }
        if (cmd.costDate() == null || parseDateSafe(cmd.costDate().trim()) == null) {
            throw new IllegalArgumentException("A valid ISO date (yyyy-MM-dd) is required.");
        }
    }

    private String normalizeCategory(String category) {
        if (category == null || category.isBlank()) return "Other";
        String trimmed = category.trim();
        for (String valid : VALID_CATEGORIES) {
            if (valid.equalsIgnoreCase(trimmed)) return valid;
        }
        throw new IllegalArgumentException("Unsupported cost category: " + category);
    }

    private String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) return FieldCost.DEFAULT_CURRENCY;
        String normalized = currency.trim().toUpperCase(Locale.ROOT);
        if (!FieldCost.DEFAULT_CURRENCY.equals(normalized)) {
            throw new IllegalArgumentException("Unsupported currency '" + normalized + "'. Only BDT is currently supported to prevent mixed-currency aggregation.");
        }
        return normalized;
    }

    private LocalDate parseDateSafe(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim().length() > 10 ? s.trim().substring(0, 10) : s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    // --- Authorization ---
    private void requireFarm(String farmId) {
        farmRepository.findById(farmId).orElseThrow(() -> new FarmNotFoundException("Farm not found: " + farmId));
    }

    private Field requireFieldBelongsToFarm(String farmId, String fieldId) {
        Field field = fieldRepository.findById(fieldId).orElseThrow(() -> new FieldNotFoundException("Field not found: " + fieldId));
        if (!farmId.equals(field.getFarmId())) {
            throw new FieldNotFoundException("Field " + fieldId + " does not belong to farm " + farmId);
        }
        return field;
    }

    private FarmMembership findActiveMembership(String farmId, String uid) {
        return membershipRepository.findMembership(farmId, uid)
                .filter(m -> m.getStatus() == MembershipStatus.ACTIVE)
                .orElse(null);
    }

    private boolean isActivelyAssigned(String farmId, String fieldId, String uid) {
        Optional<FieldAssignment> asgn = assignmentRepository.findAssignment(fieldId, uid);
        return asgn.isPresent() && farmId.equals(asgn.get().getFarmId()) && asgn.get().getStatus() == AssignmentStatus.ACTIVE;
    }

    private void requireCanWriteCost(String farmId, String fieldId, FirebaseUserDetails user) {
        FarmMembership m = findActiveMembership(farmId, user.getUid());
        if (m != null && m.getRole() == FarmRole.OWNER) return;
        if (isActivelyAssigned(farmId, fieldId, user.getUid())) return;
        throw new AccessDeniedException("Only farm OWNER or an actively assigned FARMER can create, edit, or delete field costs.");
    }

    private void requireCanReadField(String farmId, String fieldId, FirebaseUserDetails user) {
        if (findActiveMembership(farmId, user.getUid()) != null || isActivelyAssigned(farmId, fieldId, user.getUid())) return;
        throw new AccessDeniedException("You do not have access to this field's costs.");
    }

    // --- Records ---
    public record CostInput(String title, String category, BigDecimal amount, String currency, String costDate, String description) {}
    public record CostSummary(
            String farmId,
            String fieldId,
            String currency,
            BigDecimal totalCost,
            BigDecimal currentMonthCost,
            int costCount,
            Map<String, BigDecimal> categoryTotals,
            Map<String, BigDecimal> monthlyTotals,
            Map<String, BigDecimal> yearlyTotals
    ) {}
    public record FieldCostComparisonItem(String fieldId, String fieldName, BigDecimal totalCost, int costCount, String currency) {}
}
