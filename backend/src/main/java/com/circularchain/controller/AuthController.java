package com.circularchain.controller;

import com.circularchain.dto.AuthDtos;
import com.circularchain.security.AccountPrincipal;
import com.circularchain.service.AuthService;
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
            @Valid @RequestBody AuthDtos.RegisterCollectorRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerCollector(request));
    }

    @PostMapping("/recycler/register")
    public ResponseEntity<AuthDtos.AuthResponse> registerRecycler(
            @Valid @RequestBody AuthDtos.RegisterRecyclerRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerRecycler(request));
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/me")
    public AuthDtos.MeResponse me(@AuthenticationPrincipal AccountPrincipal principal) {
        return authService.me(principal);
    }
}
