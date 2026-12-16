package com.circularchain.controller;

import com.circularchain.security.AccountPrincipal;
import com.circularchain.service.PrivacyService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * The authenticated user's own privacy tools. Every call is scoped to the
 * caller: no endpoint accepts another account id.
 */
@RestController
@RequestMapping("/api/privacy")
public class PrivacyController {

    private final PrivacyService privacyService;

    public PrivacyController(PrivacyService privacyService) {
        this.privacyService = privacyService;
    }

    @GetMapping("/export")
    public ResponseEntity<Map<String, Object>> export(
            @AuthenticationPrincipal AccountPrincipal principal) {
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"circularchain-data.json\"")
                .body(privacyService.export(principal));
    }

    @PostMapping("/consent")
    public Map<String, Object> consent(@AuthenticationPrincipal AccountPrincipal principal,
                                       @RequestBody(required = false) Map<String, String> body,
                                       @RequestHeader(value = "Accept-Language", required = false) String locale) {
        String version = body == null ? null : body.get("version");
        return privacyService.acceptConsent(principal, version, locale);
    }

    @PostMapping("/erasure-request")
    public Map<String, Object> erasure(@AuthenticationPrincipal AccountPrincipal principal) {
        return privacyService.requestErasure(principal);
    }

    @GetMapping("/requests")
    public List<Map<String, Object>> requests(
            @AuthenticationPrincipal AccountPrincipal principal) {
        return privacyService.requests(principal);
    }
}
