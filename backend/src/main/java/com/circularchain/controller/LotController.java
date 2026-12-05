package com.circularchain.controller;

import com.circularchain.dto.LotDtos;
import com.circularchain.dto.MatchDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.LotService;
import com.circularchain.service.MatchingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/lots")
public class LotController {

    private final LotService lotService;
    private final MatchingService matchingService;

    public LotController(LotService lotService, MatchingService matchingService) {
        this.lotService = lotService;
        this.matchingService = matchingService;
    }

    @PostMapping
    public ResponseEntity<LotDtos.LotDetail> create(@Valid @RequestBody LotDtos.CreateLotRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(lotService.create(request, SecurityUtils.collectorId()));
    }

    @GetMapping
    public List<LotDtos.LotSummary> list() {
        return lotService.listForCollector(SecurityUtils.collectorId());
    }

    @GetMapping("/{id}")
    public LotDtos.LotDetail get(@PathVariable Long id) {
        return lotService.getForCollector(id, SecurityUtils.collectorId());
    }

    @PostMapping("/sync")
    public LotDtos.SyncLotsResponse sync(@Valid @RequestBody LotDtos.SyncLotsRequest request) {
        return lotService.sync(request, SecurityUtils.collectorId());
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
}
