package com.circularchain.controller;

import com.circularchain.dto.AdminDtos;
import com.circularchain.dto.MaterialDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.AdminService;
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

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/dashboard")
    public AdminDtos.AdminDashboardResponse dashboard() {
        return adminService.dashboard();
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
    public List<AdminDtos.AdminUserResponse> users() {
        return adminService.users();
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
    public List<AdminDtos.AdminLotResponse> lots() {
        return adminService.lots();
    }

    @GetMapping("/transactions")
    public List<AdminDtos.AdminTransactionResponse> transactions() {
        return adminService.transactions();
    }

    @GetMapping("/flagged")
    public List<AdminDtos.ActivityItem> flagged() {
        return adminService.reviewFlagged();
    }
}
