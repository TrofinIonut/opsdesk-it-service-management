package com.opsdesk.config;

import com.opsdesk.domain.Role;
import com.opsdesk.domain.User;
import com.opsdesk.repository.RoleRepository;
import com.opsdesk.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductionAdminBootstrapTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Test
    void createsAnInitialAdminOnlyWhenExplicitlyEnabledAndNoActiveAdminExists() {
        ProductionAdminBootstrap bootstrap = bootstrap(true, "  first.admin@example.test ",
                "  First Admin ", "InitialAdmin2026");
        Role adminRole = new Role();
        adminRole.setName("ADMIN");
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of());
        when(userRepository.existsByEmailIgnoreCase("first.admin@example.test")).thenReturn(false);
        when(roleRepository.findByName("ADMIN")).thenReturn(Optional.of(adminRole));
        when(passwordEncoder.encode("InitialAdmin2026")).thenReturn("bcrypt-hash");
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        bootstrap.run();

        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(user ->
                user.getEmail().equals("first.admin@example.test")
                        && user.getFullName().equals("First Admin")
                        && user.getRole() == adminRole
                        && user.getPasswordHash().equals("bcrypt-hash")
                        && user.isActive()));
    }

    @Test
    void doesNotModifyAnExistingProductionAdministrator() {
        ProductionAdminBootstrap bootstrap = bootstrap(true, "", "", "");
        User admin = new User();
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of(admin));

        bootstrap.run();

        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsEnabledBootstrapWhenPasswordIsWeak() {
        ProductionAdminBootstrap bootstrap = bootstrap(true, "admin@example.test", "Initial Admin", "weak");
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of());

        assertThatThrownBy(() -> bootstrap.run())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 8 characters");
        verify(userRepository, never()).save(any());
    }

    private ProductionAdminBootstrap bootstrap(boolean enabled, String email, String name, String password) {
        return new ProductionAdminBootstrap(userRepository, roleRepository, passwordEncoder,
                enabled, email, name, password);
    }
}
