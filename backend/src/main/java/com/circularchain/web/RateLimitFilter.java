package com.circularchain.web;

import com.circularchain.config.CircularChainProperties;
import com.circularchain.exception.ApiException;
import com.circularchain.exception.ErrorResponse;
import com.circularchain.service.RateLimitService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * IP-aware limits for the endpoints that an attacker can hammer.
 *
 * <p>Each group of endpoints has its own bucket, so a flood of login attempts
 * cannot lock a real user out of uploading a photo. The address comes from
 * {@link ClientIpResolver}: a forwarded header is only used when the direct
 * peer is a configured trusted proxy.</p>
 *
 * <p>The counter lives in memory in one process. With more than one backend
 * instance each instance counts separately: see docs/DEPLOYMENT.md. AuthService
 * also keeps a per-account limit and a database-backed lockout, which are not
 * affected by that limitation.</p>
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitService rateLimitService;
    private final CircularChainProperties properties;
    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;

    public RateLimitFilter(RateLimitService rateLimitService,
                           CircularChainProperties properties,
                           ObjectMapper objectMapper,
                           ClientIpResolver clientIpResolver) {
        this.rateLimitService = rateLimitService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        try {
            Limit limit = limitFor(path, request.getMethod());
            if (limit != null) {
                rateLimitService.check(limit.bucket() + ":" + clientIpResolver.resolve(request),
                        limit.perMinute(), Math.max(1, properties.getAuth().getRateLimitWindowSeconds()));
            }
        } catch (ApiException ex) {
            response.setStatus(ex.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getOutputStream(),
                    ErrorResponse.of(ex.getStatus().value(), ex.getCode(), ex.getMessage(), path));
            return;
        }
        chain.doFilter(request, response);
    }

    private Limit limitFor(String path, String method) {
        if (!"POST".equalsIgnoreCase(method)) {
            // Only state-changing endpoints are limited here. Reads are cheap
            // and are already protected by authentication.
            return null;
        }
        return switch (path) {
            case "/api/auth/login" -> new Limit("auth-login",
                    properties.getAuth().getLoginRateLimitPerMinute());
            case "/api/auth/register", "/api/auth/recycler/register" -> new Limit("auth-register",
                    properties.getAuth().getRegisterRateLimitPerMinute());
            case "/api/auth/change-pin" -> new Limit("auth-pin",
                    properties.getAuth().getPinChangeRateLimitPerMinute());
            case "/api/auth/refresh", "/api/auth/logout", "/api/auth/logout-all" -> new Limit("auth-session",
                    properties.getAuth().getRateLimitPerMinute());
            default -> path.startsWith("/api/uploads/")
                    ? new Limit("upload", properties.getUpload().getRateLimitPerMinute())
                    : null;
        };
    }

    private record Limit(String bucket, int perMinute) {
    }
}
