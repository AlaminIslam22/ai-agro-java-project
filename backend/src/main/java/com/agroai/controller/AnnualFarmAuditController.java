package com.agroai.controller;

import com.agroai.dto.ApiResponse;
import com.agroai.model.AnnualFarmAudit;
import com.agroai.security.FirebaseUserDetails;
import com.agroai.service.AnnualFarmAuditService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/farms/{farmId}/annual-audits")
public class AnnualFarmAuditController {

    private final AnnualFarmAuditService auditService;

    public AnnualFarmAuditController(AnnualFarmAuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<AnnualFarmAudit>>> listAudits(
            @PathVariable String farmId,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(auditService.listAudits(farmId, user), "Annual audits retrieved"));
    }

    @PostMapping("/draft")
    public ResponseEntity<ApiResponse<AnnualFarmAudit>> generateDraft(
            @PathVariable String farmId,
            @RequestParam int year,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(auditService.generateDraft(farmId, year, user), "Draft annual audit generated"));
    }

    @GetMapping("/{auditId}")
    public ResponseEntity<ApiResponse<AnnualFarmAudit>> getAudit(
            @PathVariable String farmId,
            @PathVariable String auditId,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(auditService.getAudit(farmId, auditId, user), "Annual audit retrieved"));
    }

    @PostMapping("/{auditId}/finalize")
    public ResponseEntity<ApiResponse<AnnualFarmAudit>> finalizeAudit(
            @PathVariable String farmId,
            @PathVariable String auditId,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        return ResponseEntity.ok(ApiResponse.success(auditService.finalizeAudit(farmId, auditId, user), "Annual audit finalized"));
    }

    @PostMapping("/{auditId}/reopen")
    public ResponseEntity<ApiResponse<AnnualFarmAudit>> reopenAudit(
            @PathVariable String farmId,
            @PathVariable String auditId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.ok(ApiResponse.success(auditService.reopenAudit(farmId, auditId, reason, user), "Annual audit reopened"));
    }

    @PostMapping("/{auditId}/amend")
    public ResponseEntity<ApiResponse<AnnualFarmAudit>> amendAudit(
            @PathVariable String farmId,
            @PathVariable String auditId,
            @RequestBody Map<String, String> body,
            @AuthenticationPrincipal FirebaseUserDetails user
    ) {
        String reason = body != null ? body.get("reason") : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(auditService.amendAudit(farmId, auditId, reason, user), "Annual audit amended"));
    }
}
