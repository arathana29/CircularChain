package com.circularchain.controller;

import com.circularchain.dto.PriceDtos;
import com.circularchain.service.PriceEstimateService;
import com.circularchain.service.PriceStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/prices")
public class PriceController {

    private final PriceStatsService priceStatsService;
    private final PriceEstimateService priceEstimateService;

    public PriceController(PriceStatsService priceStatsService,
                           PriceEstimateService priceEstimateService) {
        this.priceStatsService = priceStatsService;
        this.priceEstimateService = priceEstimateService;
    }

    @GetMapping("/{materialId}")
    public PriceDtos.PriceStatsResponse price(@PathVariable Long materialId,
                                              @RequestParam(required = false) String city,
                                              @RequestParam(required = false) BigDecimal offer) {
        return priceStatsService.calculate(materialId, city, offer);
    }

    /** Phase 8D: explainable estimate with provenance and a clear data status. */
    @GetMapping("/{materialId}/estimate")
    public PriceDtos.PriceEstimateResponse estimate(
            @PathVariable Long materialId,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) java.math.BigDecimal weightKg) {
        return priceEstimateService.estimate(materialId, city, weightKg);
    }
}
