package com.circularchain.controller;

import com.circularchain.dto.AiDtos;
import com.circularchain.security.SecurityUtils;
import com.circularchain.service.AiService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api")
public class AiController {

    private final AiService aiService;

    public AiController(AiService aiService) {
        this.aiService = aiService;
    }

    /** Availability for every signed-in role. */
    @GetMapping("/ai/status")
    public AiDtos.AiStatusResponse status() {
        return aiService.status();
    }

    /**
     * Preview classification before a lot exists. The image is processed on the
     * server; the browser does not send a label. Nothing is stored.
     */
    @PostMapping(value = "/ai/classify", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AiDtos.ClassifyResponse classify(@RequestParam("file") MultipartFile file) {
        return aiService.classify(file);
    }

    /** Latest stored suggestion for every item of one lot. */
    @GetMapping("/lots/{lotId}/ai")
    public AiDtos.LotAiResponse lotAi(@PathVariable Long lotId) {
        return aiService.lotAi(lotId, SecurityUtils.collectorId());
    }

    /** Explicit retry after an inference failure. */
    @PostMapping("/lots/{lotId}/items/{itemId}/ai/predict")
    public AiDtos.LotAiResponse retry(@PathVariable Long lotId, @PathVariable Long itemId) {
        return aiService.trigger(lotId, itemId, SecurityUtils.collectorId());
    }
}
