package com.opsdesk.security;

import com.opsdesk.domain.User;
import com.opsdesk.security.OpsUserDetailsService.OpsUserDetails;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Convenience accessor for the currently authenticated user.
 * Controllers and services use this instead of reaching into Spring
 * Security context directly, which keeps call-sites readable.
 */
public final class CurrentUser {

    private CurrentUser() {}

    public static User require() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof OpsUserDetails details)) {
            throw new IllegalStateException("No authenticated user in context");
        }
        return details.getPrincipal().user();
    }

    public static Long requireId() {
        return require().getId();
    }
}
