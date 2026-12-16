package com.circularchain.controller;

import com.circularchain.dto.AdminDtos;
import com.circularchain.dto.AiDtos;
import com.circularchain.dto.LedgerDtos;
import com.circularchain.dto.MaterialDtos;
import com.circularchain.dto.PageResponse;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.AdminService;
import com.circularchain.service.AiService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;
    private final AiService aiService;

    public AdminController(AdminService adminService, AiService aiService) {
        this.adminService = adminService;
        this.aiService = aiService;
    }

    @GetMapping("/dashboard")
    public AdminDtos.AdminDashboardResponse dashboard() {
        return adminService.dashboard();
    }

    /** Phase 8C/8E: stored prediction counts only. No invented accuracy. */
    @GetMapping("/ai/overview")
    public AiDtos.AdminAiOverview aiOverview() {
        return aiService.adminOverview();
    }

    /** Evaluation-ready rows: prediction beside the human-confirmed material. */
    @GetMapping("/ai/evaluation")
    public AiDtos.EvaluationResponse aiEvaluation(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return aiService.evaluation(page, size);
    }

    @GetMapping("/recyclers")
    public List<AdminDtos.AdminRecyclerResponse> recyclers() {
        return adminService.recyclers();
    }

    @PutMapping("/recyclers/{id}/approve")
    public AdminDtos.AdminRecyclerResponse approve(@PathVariable Long id) {
        return adminService.approve(id);
    }

    @PutMapping("/recyclers/{id}/reject")
    public AdminDtos.AdminRecyclerResponse reject(@PathVariable Long id) {
        return adminService.reject(id);
    }

    @PutMapping("/recyclers/{id}")
    public AdminDtos.AdminRecyclerResponse updateRecycler(
            @PathVariable Long id, @Valid @RequestBody AdminDtos.UpdateRecyclerRequest request) {
        return adminService.updateRecycler(id, request);
    }

    @GetMapping("/users")
    public PageResponse<AdminDtos.AdminUserResponse> users(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.users(page, size);
    }

    @PutMapping("/users/{id}/active")
    public ResponseEntity<Void> setActive(@PathVariable Long id, @RequestParam boolean active) {
        adminService.setAccountActive(id, active, SecurityUtils.principal().accountId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/materials")
    public List<MaterialDtos.MaterialResponse> materials() {
        return adminService.materials();
    }

    @PostMapping("/materials")
    public ResponseEntity<MaterialDtos.MaterialResponse> createMaterial(
            @Valid @RequestBody AdminDtos.CreateMaterialRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createMaterial(request));
    }

    @PutMapping("/materials/{id}")
    public MaterialDtos.MaterialResponse updateMaterial(
            @PathVariable Long id, @Valid @RequestBody AdminDtos.UpdateMaterialRequest request) {
        return adminService.updateMaterial(id, request);
    }

    @GetMapping("/prices")
    public AdminDtos.AdminPriceListResponse prices() {
        return adminService.prices();
    }

    @PostMapping("/prices")
    public ResponseEntity<AdminDtos.AdminPriceResponse> createPrice(
            @Valid @RequestBody AdminDtos.CreatePriceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createPrice(request));
    }

    @GetMapping("/lots")
    public PageResponse<AdminDtos.AdminLotResponse> lots(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.lots(page, size);
    }

    @GetMapping("/lots/{id}")
    public AdminDtos.AdminLotContextResponse lotContext(@PathVariable Long id) {
        return adminService.lotContext(id);
    }

    @GetMapping("/transactions")
    public PageResponse<AdminDtos.AdminTransactionResponse> transactions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.transactions(page, size);
    }

    @GetMapping("/disputes")
    public List<AdminDtos.DisputeResponse> disputes() {
        return adminService.disputes();
    }

    @GetMapping("/flagged")
    public List<AdminDtos.ActivityItem> flagged() {
        return adminService.reviewFlagged();
    }

    @PostMapping("/ledger/adjustment")
    public ResponseEntity<LedgerDtos.LedgerEntryResponse> adjustLedger(
            @Valid @RequestBody AdminDtos.LedgerAdjustmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.adjustLedger(request));
    }

    @GetMapping("/audit")
    public PageResponse<AdminDtos.AuditEventResponse> audit(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return adminService.auditEvents(page, size);
    }
}
