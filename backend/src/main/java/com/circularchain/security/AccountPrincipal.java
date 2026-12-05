package com.circularchain.security;

import com.circularchain.entity.Role;

/** The authenticated user, built from the JWT and the database account row. */
public record AccountPrincipal(
        Long accountId,
        String phone,
        Role role,
        Long collectorId,
        Long recyclerId
) {
    public boolean isCollector() {
        return role == Role.COLLECTOR;
    }

    public boolean isRecycler() {
        return role == Role.RECYCLER;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
