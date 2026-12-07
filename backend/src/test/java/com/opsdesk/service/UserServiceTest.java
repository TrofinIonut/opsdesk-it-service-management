package com.opsdesk.service;

import com.opsdesk.domain.User;
import com.opsdesk.domain.Role;
import com.opsdesk.dto.CreateUserRequest;
import com.opsdesk.dto.OwnPasswordChangeRequest;
import com.opsdesk.dto.UpdateOwnProfileRequest;
import com.opsdesk.dto.UpdateUserRequest;
import com.opsdesk.repository.RoleRepository;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.security.OpsUserDetailsService;
import com.opsdesk.security.UserPrincipal;
import com.opsdesk.service.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordEncoder passwordEncoder;
    @InjectMocks UserService userService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        currentUser = new User();
        currentUser.setId(42L);
        currentUser.setEmail("person@example.test");
        currentUser.setFullName("Taylor Person");
        currentUser.setPasswordHash("encoded-current");
        currentUser.setActive(true);

        var details = new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(currentUser));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, "unused", details.getAuthorities()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void changingOwnPasswordChecksCurrentAndPersistsEncodedNewPassword() {
        when(passwordEncoder.matches("current-pass1", "encoded-current")).thenReturn(true);
        when(passwordEncoder.matches("next-pass2", "encoded-current")).thenReturn(false);
        when(passwordEncoder.encode("next-pass2")).thenReturn("encoded-next");

        userService.changeOwnPassword(new OwnPasswordChangeRequest("current-pass1", "next-pass2"));

        assertThat(currentUser.getPasswordHash()).isEqualTo("encoded-next");
        verify(userRepository).save(currentUser);
    }

    @Test
    void changingOwnPasswordRejectsIncorrectCurrentPassword() {
        when(passwordEncoder.matches("wrong-pass1", "encoded-current")).thenReturn(false);

        assertThatThrownBy(() -> userService.changeOwnPassword(
                new OwnPasswordChangeRequest("wrong-pass1", "next-pass2")))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Current password is incorrect");
    }

    @Test
    void createUsesRoleNameFromApiRequest() {
        Role requesterRole = new Role();
        requesterRole.setId(2L);
        requesterRole.setName("REQUESTER");
        when(userRepository.existsByEmailIgnoreCase("new.person@example.test")).thenReturn(false);
        when(roleRepository.findByName("REQUESTER")).thenReturn(java.util.Optional.of(requesterRole));
        when(passwordEncoder.encode("AuditPassword2026")).thenReturn("encoded-audit");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User created = userService.create(new CreateUserRequest(
                "new.person@example.test", "New Person", "REQUESTER", "AuditPassword2026"));

        assertThat(created.getRole()).isSameAs(requesterRole);
        assertThat(created.getPasswordHash()).isEqualTo("encoded-audit");
        verify(userRepository).save(created);
    }

    @Test
    void updateOwnProfileNormalizesEmailAndOnlyChangesProfileFields() {
        when(userRepository.findById(42L)).thenReturn(java.util.Optional.of(currentUser));
        when(userRepository.existsByEmailIgnoreCase("new.person@example.test")).thenReturn(false);
        when(userRepository.save(currentUser)).thenReturn(currentUser);

        User updated = userService.updateOwnProfile(new UpdateOwnProfileRequest(
                "  New.Person@Example.Test ", "  New Name  "));

        assertThat(updated.getEmail()).isEqualTo("new.person@example.test");
        assertThat(updated.getFullName()).isEqualTo("New Name");
        verify(userRepository).save(currentUser);
    }

    @Test
    void updateOwnProfileRejectsAnEmailOwnedByAnotherAccount() {
        when(userRepository.findById(42L)).thenReturn(java.util.Optional.of(currentUser));
        when(userRepository.existsByEmailIgnoreCase("taken@example.test")).thenReturn(true);

        assertThatThrownBy(() -> userService.updateOwnProfile(
                new UpdateOwnProfileRequest("taken@example.test", "New Name")))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Email already in use");
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void administratorCannotDemoteTheLastActiveAdministrator() {
        currentUser.setRole(role("ADMIN"));
        User target = new User();
        target.setId(53L);
        target.setEmail("last.admin@example.test");
        target.setFullName("Last Admin");
        target.setRole(role("ADMIN"));
        target.setActive(true);
        when(userRepository.findById(53L)).thenReturn(java.util.Optional.of(target));
        when(roleRepository.findByName("REQUESTER")).thenReturn(java.util.Optional.of(role("REQUESTER")));
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of(target));

        assertThatThrownBy(() -> userService.update(53L, new UpdateUserRequest(
                "last.admin@example.test", "Last Admin", "REQUESTER", true)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("last active administrator");
    }

    @Test
    void administratorCannotDeactivateThemselvesOrTheLastActiveAdministrator() {
        currentUser.setRole(role("ADMIN"));
        User target = new User();
        target.setId(53L);
        target.setRole(role("ADMIN"));
        target.setActive(true);
        when(userRepository.findById(53L)).thenReturn(java.util.Optional.of(target));
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of(target));

        assertThatThrownBy(() -> userService.setActive(53L, false))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("last active administrator");
    }

    @Test
    void updateEndpointCannotBeUsedToDeactivateTheSignedInAdministrator() {
        currentUser.setRole(role("ADMIN"));
        when(userRepository.findById(42L)).thenReturn(java.util.Optional.of(currentUser));

        assertThatThrownBy(() -> userService.update(42L, new UpdateUserRequest(
                "person@example.test", "Taylor Person", "ADMIN", false)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("cannot deactivate themselves");
    }

    @Test
    void activeAdministratorCanBeDemotedWhenAnotherActiveAdministratorRemains() {
        currentUser.setRole(role("ADMIN"));
        User target = new User();
        target.setId(53L);
        target.setEmail("second.admin@example.test");
        target.setFullName("Second Admin");
        target.setRole(role("ADMIN"));
        target.setActive(true);
        User other = new User();
        other.setId(42L);
        other.setRole(role("ADMIN"));
        other.setActive(true);
        when(userRepository.findById(53L)).thenReturn(java.util.Optional.of(target));
        when(roleRepository.findByName("REQUESTER")).thenReturn(java.util.Optional.of(role("REQUESTER")));
        when(userRepository.lockActiveAdministrators()).thenReturn(java.util.List.of(other, target));

        User updated = userService.update(53L, new UpdateUserRequest(
                "second.admin@example.test", "Second Admin", "REQUESTER", true));

        assertThat(updated.getRole().getName()).isEqualTo("REQUESTER");
    }

    private static Role role(String name) {
        Role role = new Role();
        role.setId((long) name.hashCode());
        role.setName(name);
        return role;
    }
}
