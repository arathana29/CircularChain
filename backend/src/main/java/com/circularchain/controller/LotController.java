package com.circularchain.controller;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.MatchDtos;
import com.circularchain.dto.PaymentDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.HandoverService;
import com.circularchain.service.LotService;
import com.circularchain.service.MatchingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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

@RestController
@RequestMapping("/api/lots")
public class LotController {

    private final LotService lotService;
    private final MatchingService matchingService;
    private final HandoverService handoverService;

    public LotController(LotService lotService,
                         MatchingService matchingService,
                         HandoverService handoverService) {
        this.lotService = lotService;
        this.matchingService = matchingService;
        this.handoverService = handoverService;
    }

    @PostMapping
    public ResponseEntity<LotDtos.LotDetail> create(@Valid @RequestBody LotDtos.CreateLotRequest request) {
        var principal = SecurityUtils.principal();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(lotService.create(request, principal.collectorId(), principal.accountId()));
    }

    @GetMapping
    public List<LotDtos.LotSummary> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return lotService.listForCollector(SecurityUtils.collectorId(), page, size);
    }

    @GetMapping("/{id}")
    public LotDtos.LotDetail get(@PathVariable Long id) {
        return lotService.getForCollector(id, SecurityUtils.collectorId());
    }

    @PostMapping("/sync")
    public LotDtos.SyncLotsResponse sync(@Valid @RequestBody LotDtos.SyncLotsRequest request) {
        var principal = SecurityUtils.principal();
        return lotService.sync(request, principal.collectorId(), principal.accountId());
    }

    /** Safe collector edit: allowed only before any recycler or financial activity. */
    @PutMapping("/{id}")
    public LotDtos.LotDetail edit(@PathVariable Long id,
                                  @Valid @RequestBody LotDtos.EditLotRequest request) {
        var principal = SecurityUtils.principal();
        return lotService.edit(id, request, principal.collectorId(), principal.accountId(), principal.phone());
    }

    @GetMapping("/{id}/matches")
    public MatchDtos.MatchesResponse matches(@PathVariable Long id) {
        return matchingService.matches(id, SecurityUtils.collectorId());
    }

    @GetMapping("/{id}/journey")
    public List<LotDtos.JourneyView> journey(@PathVariable Long id) {
        return lotService.journey(id, SecurityUtils.collectorId());
    }

    @PostMapping("/{id}/select-recycler")
    public LotDtos.LotDetail selectRecycler(@PathVariable Long id,
                                            @Valid @RequestBody LotDtos.SelectRecyclerRequest request) {
        return lotService.selectRecycler(id, request.recyclerId(), SecurityUtils.collectorId());
    }

    @DeleteMapping("/{id}/selection")
    public LotDtos.LotDetail cancelSelection(@PathVariable Long id) {
        return lotService.cancelSelection(id, SecurityUtils.collectorId());
    }

    // ------------------------------------------------------------------
    // collector side of the two-sided handover
    // ------------------------------------------------------------------

    @PostMapping("/{id}/confirm-handover")
    public LotDtos.HandoverView confirmHandover(
            @PathVariable Long id,
            @RequestBody(required = false) LotDtos.ConfirmHandoverRequest request) {
        var principal = SecurityUtils.principal();
        return handoverService.confirmByCollector(
                id,
                principal.collectorId(),
                principal.phone(),
                request == null ? new LotDtos.ConfirmHandoverRequest(null, null) : request);
    }

    @PostMapping("/{id}/reject-handover")
    public LotDtos.HandoverView rejectHandover(
            @PathVariable Long id,
            @RequestBody(required = false) LotDtos.RejectHandoverRequest request) {
        var principal = SecurityUtils.principal();
        return handoverService.rejectByCollector(
                id, principal.collectorId(), request == null ? null : request.reason());
    }

    @PostMapping("/{id}/payment/confirm")
    public PaymentDtos.PaymentView confirmPayment(@PathVariable Long id) {
        return handoverService.confirmPaymentReceived(id, SecurityUtils.collectorId());
    }

    @PostMapping("/{id}/items/{itemId}/verify")
    public LotDtos.LotDetail verifyMaterial(@PathVariable Long id, @PathVariable Long itemId) {
        return lotService.verifyMaterial(id, itemId, SecurityUtils.collectorId(),
                SecurityUtils.principal().phone());
    }

    /** Human correction of the AI classification for one item. */
    @PostMapping("/{id}/items/{itemId}/material")
    public LotDtos.LotDetail correctMaterial(@PathVariable Long id,
                                             @PathVariable Long itemId,
                                             @Valid @RequestBody LotDtos.CorrectMaterialRequest request) {
        var principal = SecurityUtils.principal();
        return lotService.correctMaterial(id, itemId, principal.collectorId(),
                principal.phone(), request.materialId());
    }
}
