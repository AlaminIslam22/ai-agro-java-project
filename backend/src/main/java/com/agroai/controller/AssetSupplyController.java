package com.agroai.controller;

import com.agroai.dto.ApiResponse;
import com.agroai.model.AssetCatalogItem;
import com.agroai.model.AssetCategory;
import com.agroai.model.AssetOrder;
import com.agroai.model.AssetOrderStatus;
import com.agroai.security.FirebaseUserDetails;
import com.agroai.service.AssetSupplyService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class AssetSupplyController {

    private final AssetSupplyService assetSupplyService;

    public AssetSupplyController(AssetSupplyService assetSupplyService) {
        this.assetSupplyService = assetSupplyService;
    }

    @GetMapping("/assets/categories")
    public ResponseEntity<ApiResponse<List<AssetCategory>>> getCategories() {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.getCategories(), "Asset categories retrieved"));
    }

    @GetMapping("/assets/catalog")
    public ResponseEntity<ApiResponse<List<AssetCatalogItem>>> searchCatalog(
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "true") boolean activeOnly
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.searchCatalog(categoryId, q, activeOnly), "Asset catalog retrieved"));
    }

    @PostMapping("/farms/{farmId}/fields/{fieldId}/asset-orders")
    public ResponseEntity<ApiResponse<AssetOrder>> createOrder(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @RequestBody AssetSupplyService.CreateOrderCommand command,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        AssetOrder order = assetSupplyService.createOrder(farmId, fieldId, command, user);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(order, "Asset request submitted"));
    }

    @GetMapping("/farms/{farmId}/fields/{fieldId}/asset-orders")
    public ResponseEntity<ApiResponse<List<AssetOrder>>> listFieldOrders(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @RequestParam(required = false) AssetOrderStatus status,
            @RequestParam(defaultValue = "50") int size,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.listFieldOrders(farmId, fieldId, status, size, user), "Field asset orders retrieved"));
    }

    @GetMapping("/farms/{farmId}/asset-orders")
    public ResponseEntity<ApiResponse<List<AssetOrder>>> listFarmOrders(
            @PathVariable String farmId,
            @RequestParam(required = false) AssetOrderStatus status,
            @RequestParam(defaultValue = "100") int size,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.listFarmOrders(farmId, status, size, user), "Farm asset orders retrieved"));
    }

    @GetMapping("/farms/{farmId}/asset-orders/{orderId}")
    public ResponseEntity<ApiResponse<AssetOrder>> getOrder(
            @PathVariable String farmId,
            @PathVariable String orderId,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.getOrder(farmId, orderId, user), "Asset order retrieved"));
    }

    @PatchMapping("/farms/{farmId}/asset-orders/{orderId}/status")
    public ResponseEntity<ApiResponse<AssetOrder>> updateOrderStatus(
            @PathVariable String farmId,
            @PathVariable String orderId,
            @RequestBody AssetSupplyService.UpdateOrderStatusCommand command,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.updateOrderStatus(farmId, orderId, command, user), "Asset order updated"));
    }

    @PostMapping("/farms/{farmId}/fields/{fieldId}/asset-orders/{orderId}/confirmations")
    public ResponseEntity<ApiResponse<AssetOrder>> confirmReceipt(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @PathVariable String orderId,
            @RequestBody AssetSupplyService.ConfirmReceiptCommand command,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(assetSupplyService.confirmReceipt(farmId, fieldId, orderId, command, user), "Receipt confirmation recorded"));
    }
}
