package com.opsdesk.config;

import com.opsdesk.domain.User;
import com.opsdesk.repository.RoleRepository;
import com.opsdesk.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** One-time, explicitly enabled path to create the first production administrator. */
@Component
@Profile("prod")
public class ProductionAdminBootstrap implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductionAdminBootstrap.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String email;
    private final String fullName;
    private final String password;

    public ProductionAdminBootstrap(UserRepository userRepository,
                                    RoleRepository roleRepository,
                                    PasswordEncoder passwordEncoder,
                                    @Value("${opsdesk.bootstrap-admin.enabled:false}") boolean enabled,
                                    @Value("${opsdesk.bootstrap-admin.email:}") String email,
                                    @Value("${opsdesk.bootstrap-admin.full-name:}") String fullName,
                                    @Value("${opsdesk.bootstrap-admin.password:}") String password) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.email = email;
        this.fullName = fullName;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!enabled) return;
        if (!userRepository.lockActiveAdministrators().isEmpty()) {
            log.info("Production administrator bootstrap skipped: an active administrator already exists.");
            return;
        }
        if (email.isBlank() || fullName.isBlank() || !isStrongEnough(password)) {
            throw new IllegalStateException("Enabled administrator bootstrap requires an email, name, and a password of at least 8 characters containing a letter and digit.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException("Bootstrap email already exists; no account was changed.");
        }

        User administrator = new User();
        administrator.setEmail(normalizedEmail);
        administrator.setFullName(fullName.trim());
        administrator.setRole(roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("ADMIN role was not seeded.")));
        administrator.setPasswordHash(passwordEncoder.encode(password));
        administrator.setActive(true);
        userRepository.save(administrator);
        log.info("Created the initial production administrator. Remove bootstrap credentials from the deployment environment.");
    }

    private static boolean isStrongEnough(String value) {
        return value != null && value.matches("^(?=.*[A-Za-z])(?=.*\\d).{8,}$");
    }
}
