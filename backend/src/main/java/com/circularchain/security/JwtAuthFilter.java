package com.circularchain.security;

import com.circularchain.entity.Account;
import com.circularchain.repository.AccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Reads "Authorization: Bearer ...", loads the account and puts an
 * AccountPrincipal into the security context.
 *
 * <p>The token must carry the account's current {@code token_version}. A PIN
 * change, logout-all or account deactivation bumps the version, so every older
 * token stops working immediately even though it has not expired.</p>
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final AccountRepository accountRepository;

    public JwtAuthFilter(JwtService jwtService, AccountRepository accountRepository) {
        this.jwtService = jwtService;
        this.accountRepository = accountRepository;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(7).trim();
            JwtService.TokenClaims claims = jwtService.extract(token);
            if (claims != null && claims.phone() != null) {
                accountRepository.findByPhone(claims.phone())
                        .filter(Account::isActive)
                        .filter(account -> account.getTokenVersion() == claims.tokenVersion())
                        .filter(account -> claims.accountId() == null
                                || account.getId().equals(claims.accountId()))
                        .ifPresent(account -> {
                            AccountPrincipal principal = new AccountPrincipal(
                                    account.getId(),
                                    account.getPhone(),
                                    account.getRole(),
                                    account.getCollector() != null ? account.getCollector().getId() : null,
                                    account.getRecycler() != null ? account.getRecycler().getId() : null);
                            var authentication = new UsernamePasswordAuthenticationToken(
                                    principal, null,
                                    List.of(new SimpleGrantedAuthority("ROLE_" + account.getRole().name())));
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        });
            }
        }
        chain.doFilter(request, response);
    }
}
