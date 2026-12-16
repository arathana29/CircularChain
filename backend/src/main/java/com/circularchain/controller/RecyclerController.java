package com.circularchain.controller;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.dto.RecyclerDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.HandoverService;
import com.circularchain.service.RecyclerService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/recycler")
public class RecyclerController {

    private final HandoverService handoverService;
    private final RecyclerService recyclerService;

    public RecyclerController(HandoverService handoverService, RecyclerService recyclerService) {
        this.handoverService = handoverService;
        this.recyclerService = recyclerService;
    }

    @GetMapping("/lots")
    public List<RecyclerDtos.IncomingLotResponse> lots() {
        return handoverService.incoming(SecurityUtils.recyclerId());
    }

    @GetMapping("/lots/{id}")
    public RecyclerDtos.IncomingLotResponse lot(@PathVariable Long id) {
        return handoverService.one(id, SecurityUtils.recyclerId());
    }

    @GetMapping("/transactions")
    public List<RecyclerDtos.RecyclerTransactionResponse> transactions() {
        return handoverService.transactions(SecurityUtils.recyclerId());
    }

    @PostMapping("/lots/{id}/accept")
    public RecyclerDtos.IncomingLotResponse accept(@PathVariable Long id) {
        var principal = SecurityUtils.principal();
        return handoverService.accept(id, principal.recyclerId(), principal.phone());
    }

    @PostMapping("/lots/{id}/reject")
    public RecyclerDtos.IncomingLotResponse reject(@PathVariable Long id,
                                                   @RequestBody(required = false) RecyclerDtos.RejectRequest request) {
        return handoverService.reject(id, SecurityUtils.recyclerId(),
                request == null ? null : request.reason());
    }

    @PostMapping("/lots/{id}/offer")
    public LotDtos.OfferView offer(@PathVariable Long id,
                                   @Valid @RequestBody RecyclerDtos.OfferRequest request) {
        return handoverService.offer(id, SecurityUtils.recyclerId(), request);
    }

    /**
     * Step one of the two-sided handover. The path is unchanged for
     * compatibility, but the lot is NOT completed here: it waits for the
     * collector to confirm.
     */
    @PostMapping("/lots/{id}/confirm-handover")
    public RecyclerDtos.HandoverResponse submitHandover(
            @PathVariable Long id,
            @Valid @RequestBody RecyclerDtos.SubmitHandoverRequest request) {
        var principal = SecurityUtils.principal();
        return handoverService.submitHandover(id, principal.recyclerId(), principal.phone(), request);
    }

    @PostMapping("/handovers/{id}/payment")
    public PaymentDtos.PaymentView recordPayment(
            @PathVariable Long id,
            @Valid @RequestBody PaymentDtos.RecordPaymentRequest request) {
        var principal = SecurityUtils.principal();
        return handoverService.recordPayment(id, principal.recyclerId(), principal.phone(), request);
    }

    @GetMapping("/profile")
    public RecyclerDtos.RecyclerProfileResponse profile() {
        return recyclerService.profile(SecurityUtils.recyclerId());
    }

    @PutMapping("/materials")
    public RecyclerDtos.RecyclerProfileResponse updateMaterials(
            @Valid @RequestBody RecyclerDtos.UpdateMaterialsRequest request) {
        return recyclerService.updateMaterials(SecurityUtils.recyclerId(), request);
    }

    @GetMapping("/stats")
    public RecyclerDtos.RecyclerStatsResponse stats() {
        return recyclerService.stats(SecurityUtils.recyclerId());
    }
}
