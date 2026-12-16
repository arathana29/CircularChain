package com.circularchain.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Collections;
import java.util.Enumeration;

/**
 * Treats a request as same-origin when the Origin header names the host the
 * client addressed.
 *
 * <p>Behind a reverse proxy the SPA and the API share one public origin, but
 * Spring builds the request URL from the internal address (for example
 * {@code http://backend:8080}). It therefore classifies the browser's
 * same-origin POST as a cross-origin request and the CORS filter answers 403.
 * A same-origin request needs no CORS check, so this filter hides the Origin
 * header only when its host matches the addressed host. A real cross-origin
 * request keeps its Origin and is still checked against the allow-list.</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SameOriginHeaderFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (origin != null && addressesSameHost(origin, request)) {
            chain.doFilter(new OriginHiddenRequest(request), response);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean addressesSameHost(String origin, HttpServletRequest request) {
        String originHost;
        try {
            originHost = URI.create(origin.trim()).getHost();
        } catch (IllegalArgumentException ex) {
            return false;
        }
        if (originHost == null || originHost.isBlank()) {
            return false;
        }
        String addressed = request.getHeader("X-Forwarded-Host");
        if (addressed == null || addressed.isBlank()) {
            addressed = request.getHeader(HttpHeaders.HOST);
        }
        if (addressed == null || addressed.isBlank()) {
            addressed = request.getServerName();
        }
        String host = firstValue(addressed);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf(']') < colon) {
            host = host.substring(0, colon);
        }
        return originHost.equalsIgnoreCase(host.trim());
    }

    private String firstValue(String header) {
        int comma = header.indexOf(',');
        return (comma < 0 ? header : header.substring(0, comma)).trim();
    }

    /** Hides the Origin header from the CORS filter. Nothing else is changed. */
    private static final class OriginHiddenRequest extends HttpServletRequestWrapper {

        OriginHiddenRequest(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getHeader(String name) {
            return HttpHeaders.ORIGIN.equalsIgnoreCase(name) ? null : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return HttpHeaders.ORIGIN.equalsIgnoreCase(name)
                    ? Collections.emptyEnumeration() : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            var names = Collections.list(super.getHeaderNames());
            names.removeIf(HttpHeaders.ORIGIN::equalsIgnoreCase);
            return Collections.enumeration(names);
        }
    }
}
