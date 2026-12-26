package com.agroai.service;

import com.agroai.exception.FarmNotFoundException;
import com.agroai.exception.FieldNotFoundException;
import com.agroai.exception.InvalidStateTransitionException;
import com.agroai.model.AssetCatalogItem;
import com.agroai.model.AssetCategory;
import com.agroai.model.AssetConfirmationStatus;
import com.agroai.model.AssetOrder;
import com.agroai.model.AssetOrderPriority;
import com.agroai.model.AssetOrderStatus;
import com.agroai.model.AssignmentStatus;
import com.agroai.model.Farm;
import com.agroai.model.FarmMembership;
import com.agroai.model.FarmRole;
import com.agroai.model.Field;
import com.agroai.model.FieldAssignment;
import com.agroai.model.MembershipStatus;
import com.agroai.repository.AssetOrderRepository;
import com.agroai.repository.FarmMembershipRepository;
import com.agroai.repository.FarmRepository;
import com.agroai.repository.FieldAssignmentRepository;
import com.agroai.repository.FieldRepository;
import com.agroai.security.FirebaseUserDetails;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
public class AssetSupplyService {

    private static final Map<AssetOrderStatus, Set<AssetOrderStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(AssetOrderStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.PENDING, EnumSet.of(
                AssetOrderStatus.APPROVED, AssetOrderStatus.REJECTED, AssetOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.APPROVED, EnumSet.of(
                AssetOrderStatus.PROCESSING, AssetOrderStatus.PARTIALLY_SENT, AssetOrderStatus.SENT, AssetOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.PROCESSING, EnumSet.of(
                AssetOrderStatus.PARTIALLY_SENT, AssetOrderStatus.SENT, AssetOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.PARTIALLY_SENT, EnumSet.of(
                AssetOrderStatus.PARTIALLY_SENT, AssetOrderStatus.SENT, AssetOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.SENT, EnumSet.noneOf(AssetOrderStatus.class));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.CANCELLED, EnumSet.noneOf(AssetOrderStatus.class));
        ALLOWED_TRANSITIONS.put(AssetOrderStatus.REJECTED, EnumSet.noneOf(AssetOrderStatus.class));
    }

    private final AssetOrderRepository orderRepository;
    private final FarmRepository farmRepository;
    private final FieldRepository fieldRepository;
    private final FarmMembershipRepository membershipRepository;
    private final FieldAssignmentRepository assignmentRepository;
    private final NotificationService notificationService;

    public AssetSupplyService(
            AssetOrderRepository orderRepository,
            FarmRepository farmRepository,
            FieldRepository fieldRepository,
            FarmMembershipRepository membershipRepository,
            FieldAssignmentRepository assignmentRepository,
            NotificationService notificationService
    ) {
        this.orderRepository = orderRepository;
        this.farmRepository = farmRepository;
        this.fieldRepository = fieldRepository;
        this.membershipRepository = membershipRepository;
        this.assignmentRepository = assignmentRepository;
        this.notificationService = notificationService;
    }

    public List<AssetCategory> getCategories() {
        return AssetCatalogData.getCategories();
    }

    public List<AssetCatalogItem> searchCatalog(String categoryId, String query, boolean activeOnly) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String cat = categoryId == null ? "" : categoryId.trim();
        return AssetCatalogData.getAllItems().stream()
                .filter(item -> !activeOnly || item.isActive())
                .filter(item -> cat.isEmpty() || cat.equalsIgnoreCase(item.getCategoryId()))
                .filter(item -> q.isEmpty()
                        || item.getName().toLowerCase(Locale.ROOT).contains(q)
                        || (item.getDescription() != null && item.getDescription().toLowerCase(Locale.ROOT).contains(q))
                        || item.getCategoryName().toLowerCase(Locale.ROOT).contains(q))
                .toList();
    }

    public AssetOrder createOrder(String farmId, String fieldId, CreateOrderCommand cmd, FirebaseUserDetails user) {
        Farm farm = requireFarm(farmId);
        Field field = requireFieldBelongsToFarm(farmId, fieldId);
        String actorRole = requireCanCreateRequest(farmId, fieldId, user);

        if (cmd == null || cmd.items() == null || cmd.items().isEmpty()) {
            throw new IllegalArgumentException("At least one asset item must be selected.");
        }

        if (cmd.idempotencyKey() != null && !cmd.idempotencyKey().isBlank()) {
            Optional<AssetOrder> existing = orderRepository.findByIdempotencyKey(farmId, fieldId, cmd.idempotencyKey().trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        Instant now = Instant.now();
        String orderId = "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        AssetOrder order = new AssetOrder();
        order.setOrderId(orderId);
        order.setFarmId(farmId);
        order.setFarmName(farm.getName());
        order.setFieldId(fieldId);
        order.setFieldName(field.getName());
        order.setFarmerId(user.getUid());
        order.setFarmerName(user.getName() != null && !user.getName().isBlank() ? user.getName() : user.getEmail());
        order.setIdempotencyKey(cmd.idempotencyKey() != null && !cmd.idempotencyKey().isBlank() ? cmd.idempotencyKey().trim() : null);
        order.setPriority(cmd.priority() != null ? cmd.priority() : AssetOrderPriority.NORMAL);
        order.setRequiredDate(cmd.requiredDate());
        order.setStatus(AssetOrderStatus.PENDING);
        order.setLatestMessage("Asset request submitted for " + field.getName());
        order.setCreatedAt(now);
        order.setUpdatedAt(now);
        order.setVersion(1);

        List<AssetOrder.AssetOrderItem> items = new ArrayList<>();
        for (CreateOrderItemInput input : cmd.items()) {
            AssetCatalogItem catalog = AssetCatalogData.findById(input.assetId());
            if (catalog == null || !catalog.isActive()) {
                throw new IllegalArgumentException("Invalid or inactive asset ID: " + input.assetId());
            }
            if (input.quantity() <= 0 || !Double.isFinite(input.quantity())) {
                throw new IllegalArgumentException("Quantity must be positive for " + catalog.getName());
            }
            String unit = (input.unit() == null || input.unit().isBlank()) ? catalog.getDefaultUnit() : input.unit().trim();
            if (catalog.getAllowedUnits() != null && !catalog.getAllowedUnits().isEmpty()
                    && catalog.getAllowedUnits().stream().noneMatch(u -> u.equalsIgnoreCase(unit))) {
                throw new IllegalArgumentException("Unsupported unit '" + unit + "' for " + catalog.getName()
                        + ". Allowed: " + catalog.getAllowedUnits());
            }
            AssetOrder.AssetOrderItem item = new AssetOrder.AssetOrderItem();
            item.setItemId("item-" + UUID.randomUUID().toString().substring(0, 8));
            item.setAssetId(catalog.getAssetId());
            item.setAssetName(catalog.getName());
            item.setCategoryId(catalog.getCategoryId());
            item.setImageRef(catalog.getImageRef());
            item.setUnit(unit);
            item.setDescription(input.description());
            item.setRequestedQuantity(input.quantity());
            items.add(item);
        }
        order.setItems(items);

        AssetOrder.AssetOrderStatusHistory createdEvent = new AssetOrder.AssetOrderStatusHistory();
        createdEvent.setHistoryId("aoh-" + UUID.randomUUID());
        createdEvent.setOrderId(orderId);
        createdEvent.setFarmId(farmId);
        createdEvent.setFieldId(fieldId);
        createdEvent.setFromStatus(null);
        createdEvent.setToStatus(AssetOrderStatus.PENDING);
        createdEvent.setMessage("Submitted " + items.size() + " asset item(s) for " + field.getName());
        createdEvent.setActorUid(user.getUid());
        createdEvent.setActorRole(actorRole);
        createdEvent.setCreatedAt(now);
        order.getHistory().add(createdEvent);

        orderRepository.save(order, createdEvent, null);

        // Notify farm owner(s) via existing AgroAI notification service
        if (farm.getOwnerUid() != null && !farm.getOwnerUid().equals(user.getUid())) {
            notificationService.tryNotify(
                    farm.getOwnerUid(),
                    "ASSET_ORDER_SUBMITTED",
                    "New asset request for " + field.getName(),
                    orderId + " • " + items.size() + " item(s) requested (" + order.getPriority().name() + ")",
                    "ASSET_ORDER",
                    orderId,
                    farmId
            );
        }
        return order;
    }

    public List<AssetOrder> listFieldOrders(String farmId, String fieldId, AssetOrderStatus status, int limit, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireCanReadField(farmId, fieldId, user);
        return orderRepository.findByField(farmId, fieldId, status, limit);
    }

    public List<AssetOrder> listFarmOrders(String farmId, AssetOrderStatus status, int limit, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireActiveMember(farmId, user);
        return orderRepository.findByFarm(farmId, status, limit);
    }

    public AssetOrder getOrder(String farmId, String orderId, FirebaseUserDetails user) {
        requireFarm(farmId);
        AssetOrder order = orderRepository.findById(orderId)
                .filter(o -> farmId.equals(o.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Asset order not found in farm: " + orderId));
        requireCanReadField(farmId, order.getFieldId(), user);
        return order;
    }

    public AssetOrder updateOrderStatus(String farmId, String orderId, UpdateOrderStatusCommand cmd, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireOwner(farmId, user);

        if (cmd == null || cmd.targetStatus() == null) {
            throw new IllegalArgumentException("targetStatus is required.");
        }

        AssetOrder order = orderRepository.findById(orderId)
                .filter(o -> farmId.equals(o.getFarmId()))
                .orElseThrow(() -> new IllegalArgumentException("Asset order not found in farm: " + orderId));

        AssetOrderStatus from = order.getStatus();
        AssetOrderStatus to = cmd.targetStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw new InvalidStateTransitionException("Cannot transition asset order from " + from + " to " + to);
        }

        if (cmd.itemUpdates() != null && !cmd.itemUpdates().isEmpty()) {
            for (ItemSupplyUpdate upd : cmd.itemUpdates()) {
                AssetOrder.AssetOrderItem item = order.getItems().stream()
                        .filter(i -> i.getItemId().equals(upd.itemId()))
                        .findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Asset order item not found: " + upd.itemId()));
                if (upd.approvedQuantity() != null) {
                    if (upd.approvedQuantity() < 0) throw new IllegalArgumentException("approvedQuantity cannot be negative.");
                    item.setApprovedQuantity(upd.approvedQuantity());
                }
                if (upd.suppliedQuantity() != null) {
                    if (!Double.isFinite(upd.suppliedQuantity()) || upd.suppliedQuantity() < 0) {
                        throw new IllegalArgumentException("suppliedQuantity cannot be negative or non-finite.");
                    }
                    if (to != AssetOrderStatus.PARTIALLY_SENT && to != AssetOrderStatus.SENT && upd.suppliedQuantity() > item.getSuppliedQuantity()) {
                        throw new InvalidStateTransitionException("Supplied quantity can only increase during PARTIALLY_SENT or SENT status.");
                    }
                    if (upd.suppliedQuantity() < item.getSuppliedQuantity()) {
                        throw new InvalidStateTransitionException("suppliedQuantity cannot decrease below previously supplied quantity ("
                                + item.getSuppliedQuantity() + ").");
                    }
                    double maxAllowed = item.getApprovedQuantity() > 0 ? item.getApprovedQuantity() : item.getRequestedQuantity();
                    if (upd.suppliedQuantity() > maxAllowed + 1e-9) {
                        throw new IllegalArgumentException("suppliedQuantity (" + upd.suppliedQuantity()
                                + ") exceeds approved quantity (" + maxAllowed + ") for " + item.getAssetName() + ".");
                    }
                    item.setSuppliedQuantity(upd.suppliedQuantity());
                }
            }
        } else if (to == AssetOrderStatus.APPROVED) {
            for (AssetOrder.AssetOrderItem item : order.getItems()) {
                if (item.getApprovedQuantity() <= 0) {
                    item.setApprovedQuantity(item.getRequestedQuantity());
                }
            }
        } else if (to == AssetOrderStatus.SENT) {
            for (AssetOrder.AssetOrderItem item : order.getItems()) {
                double targetQty = item.getApprovedQuantity() > 0 ? item.getApprovedQuantity() : item.getRequestedQuantity();
                if (item.getSuppliedQuantity() < targetQty) {
                    item.setSuppliedQuantity(targetQty);
                }
            }
        }

        Instant now = Instant.now();
        order.setStatus(to);
        order.setUpdatedAt(now);
        order.setVersion(order.getVersion() + 1);
        if (to == AssetOrderStatus.PARTIALLY_SENT || to == AssetOrderStatus.SENT) {
            order.setSuppliedAt(cmd.supplyDate() != null && !cmd.supplyDate().isBlank() ? cmd.supplyDate().trim() : now.toString());
        }
        String msg = (cmd.message() != null && !cmd.message().isBlank())
                ? cmd.message().trim()
                : "Order status updated to " + to.name();
        order.setLatestMessage(msg);

        AssetOrder.AssetOrderStatusHistory event = new AssetOrder.AssetOrderStatusHistory();
        event.setHistoryId("aoh-" + UUID.randomUUID());
        event.setOrderId(order.getOrderId());
        event.setFarmId(order.getFarmId());
        event.setFieldId(order.getFieldId());
        event.setFromStatus(from);
        event.setToStatus(to);
        event.setMessage(msg);
        event.setActorUid(user.getUid());
        event.setActorRole(FarmRole.OWNER.name());
        event.setCreatedAt(now);
        order.getHistory().add(event);

        orderRepository.save(order, event, null);

        if (order.getFarmerId() != null && !order.getFarmerId().equals(user.getUid())) {
            notificationService.tryNotify(
                    order.getFarmerId(),
                    "ASSET_ORDER_STATUS_UPDATED",
                    "Asset order " + order.getOrderId() + ": " + to.name().replace('_', ' '),
                    msg + " (" + order.getFieldName() + ")",
                    "ASSET_ORDER",
                    order.getOrderId(),
                    farmId
            );
        }
        return order;
    }

    public AssetOrder confirmReceipt(String farmId, String fieldId, String orderId, ConfirmReceiptCommand cmd, FirebaseUserDetails user) {
        requireFarm(farmId);
        requireFieldBelongsToFarm(farmId, fieldId);
        requireAssignedFarmer(farmId, fieldId, user);

        if (cmd == null || cmd.status() == null || cmd.assetItemId() == null || cmd.assetItemId().isBlank()) {
            throw new IllegalArgumentException("assetItemId and confirmation status are required.");
        }
        if ((cmd.status() == AssetConfirmationStatus.NOT_RECEIVED || cmd.status() == AssetConfirmationStatus.RETURNED)
                && (cmd.note() == null || cmd.note().isBlank())) {
            throw new IllegalArgumentException("An explanatory note is required for " + cmd.status().name() + ".");
        }

        AssetOrder order = orderRepository.findById(orderId)
                .filter(o -> farmId.equals(o.getFarmId()) && fieldId.equals(o.getFieldId()))
                .orElseThrow(() -> new IllegalArgumentException("Asset order not found in field: " + orderId));

        if (order.getStatus() != AssetOrderStatus.SENT && order.getStatus() != AssetOrderStatus.PARTIALLY_SENT) {
            throw new InvalidStateTransitionException("Receipt confirmation is allowed only after assets are PARTIALLY_SENT or SENT.");
        }

        AssetOrder.AssetOrderItem item = order.getItems().stream()
                .filter(i -> i.getItemId().equals(cmd.assetItemId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Asset order item not found: " + cmd.assetItemId()));

        double alreadyConfirmed = item.getReceivedQuantity() + item.getNotReceivedQuantity() + item.getReturnedQuantity();
        double remaining = Math.max(0.0, item.getSuppliedQuantity() - alreadyConfirmed);
        double qty = (cmd.quantity() != null && cmd.quantity() > 0) ? cmd.quantity() : remaining;
        if (!Double.isFinite(qty) || qty <= 0) {
            throw new IllegalArgumentException("Remaining unconfirmed supplied quantity is 0 for " + item.getAssetName() + ".");
        }
        if (qty > remaining + 1e-6) {
            throw new IllegalArgumentException("Confirmation quantity (" + qty + ") exceeds remaining unconfirmed supplied quantity ("
                    + remaining + ") for " + item.getAssetName() + ".");
        }

        switch (cmd.status()) {
            case RECEIVED -> item.setReceivedQuantity(item.getReceivedQuantity() + qty);
            case NOT_RECEIVED -> item.setNotReceivedQuantity(item.getNotReceivedQuantity() + qty);
            case RETURNED -> item.setReturnedQuantity(item.getReturnedQuantity() + qty);
        }

        Instant now = Instant.now();
        AssetOrder.AssetSupplyConfirmation conf = new AssetOrder.AssetSupplyConfirmation();
        conf.setConfirmationId("asc-" + UUID.randomUUID());
        conf.setOrderId(order.getOrderId());
        conf.setFarmId(farmId);
        conf.setFieldId(fieldId);
        conf.setAssetItemId(item.getItemId());
        conf.setAssetName(item.getAssetName());
        conf.setStatus(cmd.status());
        conf.setQuantity(qty);
        conf.setFarmerUid(user.getUid());
        conf.setNote(cmd.note() != null ? cmd.note().trim() : null);
        conf.setConfirmedAt(now);
        order.getConfirmations().add(conf);

        String message = item.getAssetName() + " marked " + cmd.status().name() + " (" + qty + " " + item.getUnit() + ")"
                + (conf.getNote() != null && !conf.getNote().isBlank() ? " — " + conf.getNote() : "");
        order.setLatestMessage(message);
        order.setUpdatedAt(now);
        order.setVersion(order.getVersion() + 1);

        AssetOrder.AssetOrderStatusHistory hist = new AssetOrder.AssetOrderStatusHistory();
        hist.setHistoryId("aoh-" + UUID.randomUUID());
        hist.setOrderId(order.getOrderId());
        hist.setFarmId(farmId);
        hist.setFieldId(fieldId);
        hist.setFromStatus(order.getStatus());
        hist.setToStatus(order.getStatus());
        hist.setMessage("Farmer confirmation: " + message);
        hist.setActorUid(user.getUid());
        hist.setActorRole("FARMER");
        hist.setCreatedAt(now);
        order.getHistory().add(hist);

        orderRepository.save(order, hist, conf);
        return order;
    }

    // --- Authorization Helpers ---
    private Farm requireFarm(String farmId) {
        return farmRepository.findById(farmId)
                .orElseThrow(() -> new FarmNotFoundException("Farm not found: " + farmId));
    }

    private Field requireFieldBelongsToFarm(String farmId, String fieldId) {
        Field field = fieldRepository.findById(fieldId)
                .orElseThrow(() -> new FieldNotFoundException("Field not found: " + fieldId));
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
        return asgn.isPresent()
                && farmId.equals(asgn.get().getFarmId())
                && asgn.get().getStatus() == AssignmentStatus.ACTIVE;
    }

    private void requireOwner(String farmId, FirebaseUserDetails user) {
        FarmMembership m = findActiveMembership(farmId, user.getUid());
        if (m == null || m.getRole() != FarmRole.OWNER) {
            throw new AccessDeniedException("Only active farm OWNER can perform this asset supply action.");
        }
    }

    private void requireActiveMember(String farmId, FirebaseUserDetails user) {
        if (findActiveMembership(farmId, user.getUid()) == null) {
            throw new AccessDeniedException("Active farm membership required.");
        }
    }

    private String requireCanCreateRequest(String farmId, String fieldId, FirebaseUserDetails user) {
        FarmMembership m = findActiveMembership(farmId, user.getUid());
        if (m != null && m.getRole() == FarmRole.OWNER) {
            return FarmRole.OWNER.name();
        }
        if (isActivelyAssigned(farmId, fieldId, user.getUid())) {
            return "FARMER";
        }
        throw new AccessDeniedException("Only the farm OWNER or an actively assigned FARMER can submit asset requests for this field.");
    }

    private void requireAssignedFarmer(String farmId, String fieldId, FirebaseUserDetails user) {
        if (!isActivelyAssigned(farmId, fieldId, user.getUid())) {
            throw new AccessDeniedException("Only an actively assigned FARMER for this field can confirm receipt.");
        }
    }

    private void requireCanReadField(String farmId, String fieldId, FirebaseUserDetails user) {
        if (findActiveMembership(farmId, user.getUid()) != null || isActivelyAssigned(farmId, fieldId, user.getUid())) {
            return;
        }
        throw new AccessDeniedException("You do not have access to this field's asset records.");
    }

    // --- Command Records ---
    public record CreateOrderItemInput(String assetId, double quantity, String unit, String description) {}
    public record CreateOrderCommand(List<CreateOrderItemInput> items, AssetOrderPriority priority, String requiredDate, String idempotencyKey) {}
    public record ItemSupplyUpdate(String itemId, Double approvedQuantity, Double suppliedQuantity) {}
    public record UpdateOrderStatusCommand(AssetOrderStatus targetStatus, String message, String supplyDate, List<ItemSupplyUpdate> itemUpdates) {}
    public record ConfirmReceiptCommand(String assetItemId, AssetConfirmationStatus status, Double quantity, String note) {}
}
