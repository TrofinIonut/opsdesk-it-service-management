package com.opsdesk.security;

import com.opsdesk.domain.User;
import com.opsdesk.repository.UserRepository;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;

/**
 * Loads users by email and adapts them to Spring Security's
 * {@link UserDetails} contract.
 */
@Service
public class OpsUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public OpsUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByEmailIgnoreCase(username)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user: " + username));
        if (!user.isActive()) {
            throw new UsernameNotFoundException("Account is deactivated: " + username);
        }
        return new OpsUserDetails(new UserPrincipal(user));
    }

    /** Custom UserDetails that wraps our {@link UserPrincipal}. */
    public static class OpsUserDetails implements UserDetails {

        private final UserPrincipal principal;

        public OpsUserDetails(UserPrincipal principal) {
            this.principal = principal;
        }

        public UserPrincipal getPrincipal() {
            return principal;
        }

        /** Exposes the stable user id to Spring Security method expressions. */
        public Long getId() {
            return principal.id();
        }

        @Override public Collection<? extends GrantedAuthority> getAuthorities() {
            String role = principal.user().getRole() != null
                    ? principal.user().getRole().getName() : "REQUESTER";
            return List.of(new SimpleGrantedAuthority("ROLE_" + role));
        }

        @Override public String getPassword() {
            return principal.user().getPasswordHash();
        }

        @Override public String getUsername() {
            return principal.user().getEmail();
        }

        @Override public boolean isAccountNonExpired() { return true; }
        @Override public boolean isAccountNonLocked() { return true; }
        @Override public boolean isCredentialsNonExpired() { return true; }
        @Override public boolean isEnabled() {
            return principal.user().isActive();
        }
    }
}
