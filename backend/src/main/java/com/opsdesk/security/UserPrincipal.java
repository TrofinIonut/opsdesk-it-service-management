package com.opsdesk.security;

import com.opsdesk.domain.User;

import java.util.Objects;

/**
 * Spring Security principal wrapper holding the domain {@link User}.
 * Storing the full entity lets services use it directly without an
 * extra DB round-trip per request.
 */
public record UserPrincipal(User user) {

    public Long id() { return user.getId(); }

    public String email() { return user.getEmail(); }

    public String roleName() { return Objects.requireNonNullElse(user.getRole(), null) != null
            ? user.getRole().getName() : null; }

    public boolean hasRole(String name) {
        return roleName() != null && roleName().equals(name);
    }

    public boolean isStaff() {
        return hasRole("TECHNICIAN") || hasRole("ADMIN");
    }
}
