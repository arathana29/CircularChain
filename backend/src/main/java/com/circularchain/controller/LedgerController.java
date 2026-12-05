package com.circularchain.controller;

import com.circularchain.dto.LedgerDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.LedgerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/ledger")
public class LedgerController {

    private final LedgerService ledgerService;

    public LedgerController(LedgerService ledgerService) {
        this.ledgerService = ledgerService;
    }

    @GetMapping
    public List<LedgerDtos.LedgerEntryResponse> entries() {
        return ledgerService.entries(SecurityUtils.collectorId());
    }

    @GetMapping("/summary")
    public LedgerDtos.LedgerSummary summary() {
        return ledgerService.summary(SecurityUtils.collectorId());
    }
}
