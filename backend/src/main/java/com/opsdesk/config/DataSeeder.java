package com.opsdesk.config;

import com.opsdesk.domain.Role;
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

/**
 * Seeds demo users with bcrypt-hashed passwords when the `dev` profile
 * is active. Credentials are sourced from environment variables so they
 * can be overridden in any environment without touching source code.
 */
@Component
@Profile("dev")
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${SEED_ADMIN_EMAIL:admin@opsdesk.local}")
    private String adminEmail;
    @Value("${SEED_ADMIN_PASSWORD:Admin!Pass1234}")
    private String adminPassword;
    @Value("${SEED_TECH_EMAIL:tech@opsdesk.local}")
    private String techEmail;
    @Value("${SEED_TECH_PASSWORD:Tech!Pass1234}")
    private String techPassword;
    @Value("${SEED_REQUESTER_EMAIL:user@opsdesk.local}")
    private String requesterEmail;
    @Value("${SEED_REQUESTER_PASSWORD:User!Pass1234}")
    private String requesterPassword;

    public DataSeeder(UserRepository userRepository,
                      RoleRepository roleRepository,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        seedUser(1001L, adminEmail, "Ada Admin", "ADMIN", adminPassword);
        seedUser(1002L, techEmail, "Theo Tech", "TECHNICIAN", techPassword);
        seedUser(1003L, "tech2@opsdesk.local", "Tara Tech", "TECHNICIAN", "Tech2!Pass1234");
        seedUser(1004L, requesterEmail, "Riley Requester", "REQUESTER", requesterPassword);
        seedUser(1005L, "user2@opsdesk.local", "Sam Staff", "REQUESTER", "User2!Pass1234");
    }

    private void seedUser(Long id, String email, String fullName, String roleName, String password) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.findById(id).orElseGet(User::new);
        user.setId(id);
        user.setEmail(email);
        user.setFullName(fullName);
        user.setRole(role);
        user.setActive(true);
        // Always re-hash in dev so password changes are picked up after restarts.
        user.setPasswordHash(passwordEncoder.encode(password));
        userRepository.save(user);
        log.info("Seeded user id={} email={} role={}", id, email, roleName);
    }
}
