package com.agroai.service;

import com.agroai.exception.InvalidStateTransitionException;
import com.agroai.model.AnnualFarmAudit;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class AssetSupplyAndCostAndAuditTest {

    private AssetOrderRepository orderRepository;
    private FieldCostRepository costRepository;
    private AnnualFarmAuditRepository auditRepository;
    private FarmRepository farmRepository;
    private FieldRepository fieldRepository;
    private FarmMembershipRepository membershipRepository;
    private FieldAssignmentRepository assignmentRepository;
    private NotificationService notificationService;

    private AssetSupplyService assetService;
    private FieldCostService costService;
    private AnnualFarmAuditService auditService;

    private FirebaseUserDetails owner;
    private FirebaseUserDetails farmer;
    private FirebaseUserDetails observer;
    private Farm farm;
    private Field field1;
    private Field field2;

    @BeforeEach
    void setUp() {
        var firebaseConfig = mock(com.agroai.config.FirebaseConfig.class);
        when(firebaseConfig.isInitialized()).thenReturn(false);
        when(firebaseConfig.isConfigured()).thenReturn(false);

        orderRepository = new AssetOrderRepository(firebaseConfig, null);
        costRepository = new FieldCostRepository(firebaseConfig, null);
        auditRepository = new AnnualFarmAuditRepository(firebaseConfig, null);
        farmRepository = mock(FarmRepository.class);
        fieldRepository = mock(FieldRepository.class);
        membershipRepository = mock(FarmMembershipRepository.class);
        assignmentRepository = mock(FieldAssignmentRepository.class);
        notificationService = mock(NotificationService.class);

        assetService = new AssetSupplyService(orderRepository, farmRepository, fieldRepository, membershipRepository, assignmentRepository, notificationService);
        costService = new FieldCostService(costRepository, farmRepository, fieldRepository, membershipRepository, assignmentRepository);
        auditService = new AnnualFarmAuditService(auditRepository, farmRepository, fieldRepository, orderRepository, costRepository, membershipRepository, assignmentRepository);

        owner = new FirebaseUserDetails("owner-1", "owner@agroai.test", "Owner One", true, Map.of());
        farmer = new FirebaseUserDetails("farmer-1", "farmer@agroai.test", "Farmer One", true, Map.of());
        observer = new FirebaseUserDetails("obs-1", "obs@agroai.test", "Observer One", true, Map.of());

        farm = new Farm();
        farm.setFarmId("farm-1");
        farm.setName("Green Valley Farm");
        farm.setOwnerUid(owner.getUid());

        field1 = new Field();
        field1.setFieldId("fld-1");
        field1.setFarmId("farm-1");
        field1.setName("Field 01");

        field2 = new Field();
        field2.setFieldId("fld-2");
        field2.setFarmId("farm-1");
        field2.setName("Field 02");

        when(farmRepository.findById("farm-1")).thenReturn(Optional.of(farm));
        when(fieldRepository.findById("fld-1")).thenReturn(Optional.of(field1));
        when(fieldRepository.findById("fld-2")).thenReturn(Optional.of(field2));
        when(fieldRepository.findByFarmId("farm-1")).thenReturn(List.of(field1, field2));

        FarmMembership ownerMbr = new FarmMembership();
        ownerMbr.setFarmId("farm-1");
        ownerMbr.setUserId(owner.getUid());
        ownerMbr.setRole(FarmRole.OWNER);
        ownerMbr.setStatus(MembershipStatus.ACTIVE);
        when(membershipRepository.findMembership("farm-1", owner.getUid())).thenReturn(Optional.of(ownerMbr));

        FarmMembership obsMbr = new FarmMembership();
        obsMbr.setFarmId("farm-1");
        obsMbr.setUserId(observer.getUid());
        obsMbr.setRole(FarmRole.OBSERVER);
        obsMbr.setStatus(MembershipStatus.ACTIVE);
        when(membershipRepository.findMembership("farm-1", observer.getUid())).thenReturn(Optional.of(obsMbr));

        FieldAssignment asgn = new FieldAssignment();
        asgn.setFarmId("farm-1");
        asgn.setFieldId("fld-1");
        asgn.setFarmerId(farmer.getUid());
        asgn.setStatus(AssignmentStatus.ACTIVE);
        when(assignmentRepository.findAssignment("fld-1", farmer.getUid())).thenReturn(Optional.of(asgn));
        when(assignmentRepository.findActiveAssignmentsByFarmer(farmer.getUid())).thenReturn(List.of(asgn));
    }

    @Test
    void catalogContainsAllNineCategoriesAndSupportsSearch() {
        assertEquals(9, assetService.getCategories().size());
        assertTrue(assetService.searchCatalog("iot-smart-farming", null, true).size() >= 15);
        assertFalse(assetService.searchCatalog(null, "Soil Moisture Sensor", true).isEmpty());
    }

    @Test
    void orderCreationIsIdempotentNotifiesOwnerAndIsolatesFields() {
        var cmd = new AssetSupplyService.CreateOrderCommand(
                List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 25, "kg", "Boro rice")),
                AssetOrderPriority.URGENT,
                "2026-12-30",
                "idem-123"
        );
        AssetOrder first = assetService.createOrder("farm-1", "fld-1", cmd, farmer);
        AssetOrder second = assetService.createOrder("farm-1", "fld-1", cmd, farmer);

        assertEquals(first.getOrderId(), second.getOrderId());
        assertEquals(AssetOrderStatus.PENDING, first.getStatus());
        assertEquals(1, assetService.listFieldOrders("farm-1", "fld-1", null, 50, owner).size());
        assertEquals(0, assetService.listFieldOrders("farm-1", "fld-2", null, 50, owner).size());
        verify(notificationService, times(1)).tryNotify(eq(owner.getUid()), eq("ASSET_ORDER_SUBMITTED"), anyString(), anyString(), eq("ASSET_ORDER"), eq(first.getOrderId()), eq("farm-1"));
    }

    @Test
    void ownerSupplyLifecycleAndFarmerConfirmationPreserveDistinction() {
        var cmd = new AssetSupplyService.CreateOrderCommand(
                List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_08", 10, "bag", "Urea")),
                AssetOrderPriority.NORMAL,
                null,
                "idem-flow"
        );
        AssetOrder order = assetService.createOrder("farm-1", "fld-1", cmd, farmer);
        String itemId = order.getItems().get(0).getItemId();

        // Illegal jump PENDING -> SENT blocked
        assertThrows(InvalidStateTransitionException.class, () ->
                assetService.updateOrderStatus("farm-1", order.getOrderId(),
                        new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.SENT, "skip", null, null), owner));

        // Observer blocked
        assertThrows(AccessDeniedException.class, () ->
                assetService.updateOrderStatus("farm-1", order.getOrderId(),
                        new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.APPROVED, "no", null, null), observer));

        // Approve -> Partial supply -> Farmer confirm NOT_RECEIVED requires note
        assetService.updateOrderStatus("farm-1", order.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.APPROVED, "Approved", null, null), owner);
        assetService.updateOrderStatus("farm-1", order.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.PARTIALLY_SENT, "Sent 4 bags", "2026-12-24",
                        List.of(new AssetSupplyService.ItemSupplyUpdate(itemId, 10.0, 4.0))), owner);

        assertEquals(0.0, orderRepository.findById(order.getOrderId()).get().getItems().get(0).getReceivedQuantity());
        assertThrows(IllegalArgumentException.class, () ->
                assetService.confirmReceipt("farm-1", "fld-1", order.getOrderId(),
                        new AssetSupplyService.ConfirmReceiptCommand(itemId, AssetConfirmationStatus.NOT_RECEIVED, 1.0, " "), farmer));

        AssetOrder confirmed = assetService.confirmReceipt("farm-1", "fld-1", order.getOrderId(),
                new AssetSupplyService.ConfirmReceiptCommand(itemId, AssetConfirmationStatus.RECEIVED, 4.0, "Good bags"), farmer);
        assertEquals(4.0, confirmed.getItems().get(0).getReceivedQuantity());
        assertEquals(6.0, confirmed.getItems().get(0).getOutstandingQuantity());
    }

    @Test
    void fieldCostsUseExactDecimalsEnforceObserverDenyAndSoftDelete() {
        assertThrows(AccessDeniedException.class, () ->
                costService.createCost("farm-1", "fld-1",
                        new FieldCostService.CostInput("Hack", "Seeds", new BigDecimal("100"), "BDT", "2026-05-01", null), observer));

        FieldCost created = costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Seed Purchase", "Seeds", new BigDecimal("1250.50"), "BDT", "2026-05-10", "Hybrid"), farmer);
        FieldCost labor = costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Weeding", "Labor", new BigDecimal("749.50"), "BDT", "2026-05-12", null), owner);

        var summary = costService.getFieldSummary("farm-1", "fld-1", 2026, owner);
        assertEquals(new BigDecimal("2000.00"), summary.totalCost());
        assertEquals(2, summary.costCount());
        assertEquals(BigDecimal.ZERO.setScale(2), costService.getFieldSummary("farm-1", "fld-2", 2026, owner).totalCost());

        costService.softDeleteCost("farm-1", "fld-1", labor.getCostId(), "Duplicate entry", owner);
        var afterDelete = costService.getFieldSummary("farm-1", "fld-1", 2026, owner);
        assertEquals(new BigDecimal("1250.50"), afterDelete.totalCost());
        assertEquals(1, afterDelete.costCount());
        assertEquals(2, costRepository.findById(labor.getCostId()).get().getHistory().size());
        assertEquals("BDT", created.getCurrency());
    }

    @Test
    void annualAuditGeneratesSnapshotFinalizesAndCreatesVersionedAmendment() {
        assetService.createOrder("farm-1", "fld-1",
                new AssetSupplyService.CreateOrderCommand(
                        List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 10, "kg", null)),
                        AssetOrderPriority.NORMAL, null, "audit-ord-1"), farmer);
        costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Urea", "Fertilizers", new BigDecimal("3500.00"), "BDT", "2026-03-15", null), owner);

        // Observer cannot generate draft
        assertThrows(AccessDeniedException.class, () -> auditService.generateDraft("farm-1", 2026, observer));

        AnnualFarmAudit draft = auditService.generateDraft("farm-1", 2026, owner);
        assertEquals(AnnualFarmAudit.AuditStatus.DRAFT, draft.getStatus());
        assertEquals(new BigDecimal("3500.00"), draft.getTotalOperationalCost());
        assertEquals(10.0, draft.getTotalRequestedQuantity());

        AnnualFarmAudit finalized = auditService.finalizeAudit("farm-1", draft.getAuditId(), owner);
        assertEquals(AnnualFarmAudit.AuditStatus.FINALIZED, finalized.getStatus());

        // Adding a new cost does NOT silently alter finalized snapshot
        costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Pump Fuel", "Irrigation", new BigDecimal("500.00"), "BDT", "2026-06-01", null), owner);
        assertEquals(new BigDecimal("3500.00"), auditService.getAudit("farm-1", finalized.getAuditId(), owner).getTotalOperationalCost());

        // Amendment creates v2 while preserving v1
        AnnualFarmAudit amended = auditService.amendAudit("farm-1", finalized.getAuditId(), "Added June irrigation fuel", owner);
        assertEquals(2, amended.getVersion());
        assertEquals(AnnualFarmAudit.AuditStatus.AMENDED, amended.getStatus());
        assertEquals(new BigDecimal("4000.00"), amended.getTotalOperationalCost());
        assertEquals(new BigDecimal("3500.00"), auditService.getAudit("farm-1", finalized.getAuditId(), owner).getTotalOperationalCost());
        assertEquals(2, auditService.listAudits("farm-1", farmer).size());
    }

    @Test
    void auditDefectsFixed_overSupplyOverConfirmUnitsCurrencyAndIndependentOrders() {
        // 1. Unsupported unit rejected
        assertThrows(IllegalArgumentException.class, () ->
                assetService.createOrder("farm-1", "fld-1",
                        new AssetSupplyService.CreateOrderCommand(
                                List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 10, "liters_invalid", null)),
                                AssetOrderPriority.NORMAL, null, "bad-unit"), farmer));

        // 2. Two identical orders with different idempotency keys remain independent
        var sameA = assetService.createOrder("farm-1", "fld-1",
                new AssetSupplyService.CreateOrderCommand(
                        List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 100, "kg", null)),
                        AssetOrderPriority.NORMAL, null, "key-A"), farmer);
        var sameB = assetService.createOrder("farm-1", "fld-1",
                new AssetSupplyService.CreateOrderCommand(
                        List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 100, "kg", null)),
                        AssetOrderPriority.NORMAL, null, "key-B"), farmer);
        assertNotEquals(sameA.getOrderId(), sameB.getOrderId());

        // 3. Partial supply waves: 40 -> 100; reject 101 (over approved) and reject 30 (decrease)
        String itemId = sameA.getItems().get(0).getItemId();
        assetService.updateOrderStatus("farm-1", sameA.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.APPROVED, "ok", null, null), owner);
        assertThrows(IllegalArgumentException.class, () ->
                assetService.updateOrderStatus("farm-1", sameA.getOrderId(),
                        new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.PARTIALLY_SENT, "over", null,
                                List.of(new AssetSupplyService.ItemSupplyUpdate(itemId, 100.0, 101.0))), owner));
        assetService.updateOrderStatus("farm-1", sameA.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.PARTIALLY_SENT, "wave1", null,
                        List.of(new AssetSupplyService.ItemSupplyUpdate(itemId, 100.0, 40.0))), owner);
        assertThrows(InvalidStateTransitionException.class, () ->
                assetService.updateOrderStatus("farm-1", sameA.getOrderId(),
                        new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.PARTIALLY_SENT, "decrease", null,
                                List.of(new AssetSupplyService.ItemSupplyUpdate(itemId, 100.0, 30.0))), owner));
        assetService.updateOrderStatus("farm-1", sameA.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.SENT, "wave2", null,
                        List.of(new AssetSupplyService.ItemSupplyUpdate(itemId, 100.0, 100.0))), owner);

        // 4. Farmer confirmation cannot exceed supplied quantity
        assetService.confirmReceipt("farm-1", "fld-1", sameA.getOrderId(),
                new AssetSupplyService.ConfirmReceiptCommand(itemId, AssetConfirmationStatus.RECEIVED, 90.0, "ok"), farmer);
        assertThrows(IllegalArgumentException.class, () ->
                assetService.confirmReceipt("farm-1", "fld-1", sameA.getOrderId(),
                        new AssetSupplyService.ConfirmReceiptCommand(itemId, AssetConfirmationStatus.RETURNED, 15.0, "too many"), farmer));
        assetService.confirmReceipt("farm-1", "fld-1", sameA.getOrderId(),
                new AssetSupplyService.ConfirmReceiptCommand(itemId, AssetConfirmationStatus.RETURNED, 10.0, "torn bag"), farmer);

        // 5. Currency validation rejects non-BDT and exact decimals sum cleanly
        assertThrows(IllegalArgumentException.class, () ->
                costService.createCost("farm-1", "fld-1",
                        new FieldCostService.CostInput("Foreign", "Other", new BigDecimal("10.00"), "USD", "2026-07-01", null), owner));
        costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Item 1", "Seeds", new BigDecimal("100.25"), "BDT", "2026-01-01", null), owner);
        costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Item 2", "Labor", new BigDecimal("999.99"), "BDT", "2026-06-30", null), owner);
        costService.createCost("farm-1", "fld-1",
                new FieldCostService.CostInput("Item 3", "Machinery", new BigDecimal("100000.50"), "BDT", "2026-12-31", null), owner);
        assertEquals(new BigDecimal("101100.74"), costService.getFieldSummary("farm-1", "fld-1", 2026, owner).totalCost());

        // 6. Unauthorized farmer cannot submit request for another field (fld-2 is not assigned to farmer-1)
        assertThrows(AccessDeniedException.class, () ->
                assetService.createOrder("farm-1", "fld-2",
                        new AssetSupplyService.CreateOrderCommand(
                                List.of(new AssetSupplyService.CreateOrderItemInput("ast_inp_01", 5, "kg", null)),
                                AssetOrderPriority.NORMAL, null, "unauth-fld-2"), farmer));

        // 7. Empty order items rejected
        assertThrows(IllegalArgumentException.class, () ->
                assetService.createOrder("farm-1", "fld-1",
                        new AssetSupplyService.CreateOrderCommand(List.of(), AssetOrderPriority.NORMAL, null, "empty-ord"), farmer));

        // 8. Omitting quantity in confirmReceipt defaults to remaining unconfirmed quantity, and rejects when remaining is 0
        var landOrd = assetService.createOrder("farm-1", "fld-1",
                new AssetSupplyService.CreateOrderCommand(
                        List.of(new AssetSupplyService.CreateOrderItemInput("ast_land_01", 1.0, "acre", null)),
                        AssetOrderPriority.NORMAL, null, "land-1"), farmer);
        String landItemId = landOrd.getItems().get(0).getItemId();
        assetService.updateOrderStatus("farm-1", landOrd.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.APPROVED, "ok", null, null), owner);
        assetService.updateOrderStatus("farm-1", landOrd.getOrderId(),
                new AssetSupplyService.UpdateOrderStatusCommand(AssetOrderStatus.SENT, "sent", null, null), owner);
        assetService.confirmReceipt("farm-1", "fld-1", landOrd.getOrderId(),
                new AssetSupplyService.ConfirmReceiptCommand(landItemId, AssetConfirmationStatus.RECEIVED, null, "ok"), farmer);
        assertThrows(IllegalArgumentException.class, () ->
                assetService.confirmReceipt("farm-1", "fld-1", landOrd.getOrderId(),
                        new AssetSupplyService.ConfirmReceiptCommand(landItemId, AssetConfirmationStatus.RECEIVED, 1.0, "dup"), farmer));
    }
}
