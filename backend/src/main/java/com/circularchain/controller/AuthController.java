package com.circularchain.controller;

import com.circularchain.dto.AuthDtos;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.AuthResponse> registerCollector(
            @Valid @RequestBody AuthDtos.RegisterCollectorRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registerCollector(request, userAgent(servletRequest)));
    }

    @PostMapping("/recycler/register")
    public ResponseEntity<AuthDtos.AuthResponse> registerRecycler(
            @Valid @RequestBody AuthDtos.RegisterRecyclerRequest request,
            HttpServletRequest servletRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(authService.registerRecycler(request, userAgent(servletRequest)));
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request,
                                       HttpServletRequest servletRequest) {
        return authService.login(request, userAgent(servletRequest));
    }

    @PostMapping("/refresh")
    public AuthDtos.AuthResponse refresh(@Valid @RequestBody AuthDtos.RefreshRequest request,
                                         HttpServletRequest servletRequest) {
        return authService.refresh(request.refreshToken(), userAgent(servletRequest));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestBody(required = false) AuthDtos.LogoutRequest request) {
        authService.logout(request == null ? null : request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AccountPrincipal principal) {
        authService.logoutAll(principal);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/change-pin")
    public AuthDtos.AuthResponse changePin(@AuthenticationPrincipal AccountPrincipal principal,
                                           @Valid @RequestBody AuthDtos.ChangePinRequest request,
                                           HttpServletRequest servletRequest) {
        return authService.changePin(principal, request, userAgent(servletRequest));
    }

    @GetMapping("/me")
    public AuthDtos.MeResponse me(@AuthenticationPrincipal AccountPrincipal principal) {
        return authService.me(principal);
    }

    private String userAgent(HttpServletRequest request) {
        String value = request.getHeader("User-Agent");
        return value == null ? null : value.substring(0, Math.min(value.length(), 200));
    }
}
