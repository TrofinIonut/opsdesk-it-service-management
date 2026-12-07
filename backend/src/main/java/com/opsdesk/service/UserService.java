package com.opsdesk.service;

import com.opsdesk.domain.Role;
import com.opsdesk.domain.User;
import com.opsdesk.dto.ChangePasswordRequest;
import com.opsdesk.dto.CreateUserRequest;
import com.opsdesk.dto.OwnPasswordChangeRequest;
import com.opsdesk.dto.UpdateOwnProfileRequest;
import com.opsdesk.dto.UpdateUserRequest;
import com.opsdesk.repository.RoleRepository;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.security.CurrentUser;
import com.opsdesk.service.exception.AppException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public Page<User> search(String q, String role, Boolean active, Pageable pageable) {
        return userRepository.search(q, role, active, pageable);
    }

    @Transactional(readOnly = true)
    public User getById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> AppException.notFound("User"));
    }

    @Transactional
    public User create(CreateUserRequest req) {
        if (userRepository.existsByEmailIgnoreCase(req.email())) {
            throw AppException.conflict("Email already in use: " + req.email());
        }
        Role role = roleRepository.findByName(req.role())
                .orElseThrow(() -> AppException.badRequest("Unknown role: " + req.role()));

        User u = new User();
        u.setEmail(req.email().toLowerCase());
        u.setFullName(req.fullName().trim());
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        u.setActive(true);
        return userRepository.save(u);
    }

    @Transactional
    public User update(Long id, UpdateUserRequest req) {
        User me = CurrentUser.require();
        User target = getById(id);

        // prevent privilege escalation: non-admins cannot change their own role
        if (target.getId().equals(me.getId())
                && !target.getRole().getName().equals(req.role())) {
            throw AppException.forbidden("You cannot change your own role.");
        }
        if (!"ADMIN".equals(me.getRole().getName())) {
            throw AppException.forbidden("Only administrators can edit users.");
        }
        if (target.getId().equals(me.getId()) && !req.active()) {
            throw AppException.badRequest("Administrators cannot deactivate themselves.");
        }
        if (userRepository.existsByEmailIgnoreCase(req.email())
                && !target.getEmail().equalsIgnoreCase(req.email())) {
            throw AppException.conflict("Email already in use: " + req.email());
        }

        Role role = roleRepository.findByName(req.role())
                .orElseThrow(() -> AppException.badRequest("Unknown role: " + req.role()));

        if (target.isActive() && "ADMIN".equals(target.getRole().getName())
                && (!req.active() || !"ADMIN".equals(role.getName()))) {
            ensureAnotherActiveAdministratorExists(target.getId());
        }

        target.setEmail(req.email().toLowerCase());
        target.setFullName(req.fullName().trim());
        target.setRole(role);
        target.setActive(req.active());
        return target;
    }

    @Transactional
    public User updateOwnProfile(UpdateOwnProfileRequest req) {
        User principalUser = CurrentUser.require();
        User user = getById(principalUser.getId());
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String fullName = req.fullName().trim();

        if (userRepository.existsByEmailIgnoreCase(email) && !user.getEmail().equalsIgnoreCase(email)) {
            throw AppException.conflict("Email already in use: " + email);
        }

        user.setEmail(email);
        user.setFullName(fullName);
        User saved = userRepository.save(user);
        // The authenticated principal is stored in the session; keep its display data current.
        principalUser.setEmail(saved.getEmail());
        principalUser.setFullName(saved.getFullName());
        return saved;
    }

    @Transactional
    public void changeOwnPassword(OwnPasswordChangeRequest req) {
        User me = CurrentUser.require();
        if (!passwordEncoder.matches(req.currentPassword(), me.getPasswordHash())) {
            throw AppException.badRequest("Current password is incorrect.");
        }
        if (passwordEncoder.matches(req.newPassword(), me.getPasswordHash())) {
            throw AppException.badRequest("Choose a password different from your current password.");
        }
        me.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(me);
    }

    @Transactional
    public void resetPassword(Long userId, ChangePasswordRequest req) {
        User me = CurrentUser.require();
        if (!"ADMIN".equals(me.getRole().getName())) {
            throw AppException.forbidden("Only administrators can reset passwords.");
        }
        User target = getById(userId);
        target.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        userRepository.save(target);
    }

    @Transactional
    public User setActive(Long userId, boolean active) {
        User me = CurrentUser.require();
        if (!"ADMIN".equals(me.getRole().getName())) {
            throw AppException.forbidden("Only administrators can activate or deactivate accounts.");
        }
        User target = getById(userId);
        if (target.getId().equals(me.getId()) && !active) {
            throw AppException.badRequest("Administrators cannot deactivate themselves.");
        }
        if (!active && target.isActive() && "ADMIN".equals(target.getRole().getName())) {
            ensureAnotherActiveAdministratorExists(target.getId());
        }
        target.setActive(active);
        return target;
    }

    private void ensureAnotherActiveAdministratorExists(Long targetId) {
        long remaining = userRepository.lockActiveAdministrators().stream()
                .filter(admin -> !admin.getId().equals(targetId))
                .count();
        if (remaining == 0) {
            throw AppException.conflict("The last active administrator cannot be deactivated or demoted.");
        }
    }
}
