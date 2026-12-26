package com.agroai.controller;

import com.agroai.dto.ApiResponse;
import com.agroai.model.FieldCost;
import com.agroai.security.FirebaseUserDetails;
import com.agroai.service.FieldCostService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/v1")
public class FieldCostController {

    private final FieldCostService fieldCostService;

    public FieldCostController(FieldCostService fieldCostService) {
        this.fieldCostService = fieldCostService;
    }

    @GetMapping("/field-costs/categories")
    public ResponseEntity<ApiResponse<Set<String>>> getCategories() {
        return ResponseEntity.ok(ApiResponse.success(FieldCostService.VALID_CATEGORIES, "Field cost categories retrieved"));
    }

    @PostMapping("/farms/{farmId}/fields/{fieldId}/costs")
    public ResponseEntity<ApiResponse<FieldCost>> createCost(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @RequestBody FieldCostService.CostInput input,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(fieldCostService.createCost(farmId, fieldId, input, user), "Field cost recorded"));
    }

    @GetMapping("/farms/{farmId}/fields/{fieldId}/costs")
    public ResponseEntity<ApiResponse<List<FieldCost>>> listCosts(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean includeDeleted,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(
                fieldCostService.listFieldCosts(farmId, fieldId, category, year, month, q, includeDeleted, user), "Field costs retrieved"
        ));
    }

    @PutMapping("/farms/{farmId}/fields/{fieldId}/costs/{costId}")
    public ResponseEntity<ApiResponse<FieldCost>> updateCost(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @PathVariable String costId,
            @RequestBody FieldCostService.CostInput input,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(fieldCostService.updateCost(farmId, fieldId, costId, input, user), "Field cost updated"));
    }

    @DeleteMapping("/farms/{farmId}/fields/{fieldId}/costs/{costId}")
    public ResponseEntity<ApiResponse<FieldCost>> deleteCost(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @PathVariable String costId,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(fieldCostService.softDeleteCost(farmId, fieldId, costId, reason, user), "Field cost soft-deleted"));
    }

    @GetMapping("/farms/{farmId}/fields/{fieldId}/costs/summary")
    public ResponseEntity<ApiResponse<FieldCostService.CostSummary>> getFieldSummary(
            @PathVariable String farmId,
            @PathVariable String fieldId,
            @RequestParam(required = false) Integer year,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(fieldCostService.getFieldSummary(farmId, fieldId, year, user), "Field cost summary retrieved"));
    }

    @GetMapping("/farms/{farmId}/costs/comparison")
    public ResponseEntity<ApiResponse<List<FieldCostService.FieldCostComparisonItem>>> getFarmComparison(
            @PathVariable String farmId,
            @RequestParam(required = false) Integer year,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(fieldCostService.getFarmCostComparison(farmId, year, user), "Farm cost comparison retrieved"));
    }
}
