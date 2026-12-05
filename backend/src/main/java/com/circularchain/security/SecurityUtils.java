package com.circularchain.security;

import com.circularchain.exception.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static AccountPrincipal principal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AccountPrincipal p)) {
            throw ApiException.unauthorized("Please log in to continue.");
        }
        return p;
    }

    public static Long collectorId() {
        AccountPrincipal p = principal();
        if (p.collectorId() == null) {
            throw ApiException.forbidden("This action is only available to collectors.");
        }
        return p.collectorId();
    }

    public static Long recyclerId() {
        AccountPrincipal p = principal();
        if (p.recyclerId() == null) {
            throw ApiException.forbidden("This action is only available to recyclers.");
        }
        return p.recyclerId();
    }
}
