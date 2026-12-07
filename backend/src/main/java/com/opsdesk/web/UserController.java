package com.opsdesk.web;

import com.opsdesk.domain.User;
import com.opsdesk.dto.*;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.service.UserService;
import com.opsdesk.service.mapper.Mappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@SecurityRequirement(name = "cookieAuth")
@Tag(name = "Users", description = "User management (administrator) and lookups")
public class UserController {

    private final UserService userService;
    private final UserRepository userRepository;

    public UserController(UserService userService, UserRepository userRepository) {
        this.userService = userService;
        this.userRepository = userRepository;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Search users (admin only).")
    public PageResponse<UserSummary> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<User> result = userService.search(q, role, active,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "fullName")));
        return PageResponse.of(
                result.getContent().stream().map(Mappers::toSummary).toList(),
                page, size, result.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or #id == authentication.principal.id")
    @Operation(summary = "Get user details.")
    public UserDetail get(@PathVariable Long id) {
        return Mappers.toDetail(userService.getById(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a user (admin only).")
    public ResponseEntity<UserDetail> create(@Valid @RequestBody CreateUserRequest req) {
        User u = userService.create(req);
        return ResponseEntity.status(201).body(Mappers.toDetail(u));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update user (admin only).")
    public UserDetail update(@PathVariable Long id, @Valid @RequestBody UpdateUserRequest req) {
        return Mappers.toDetail(userService.update(id, req));
    }

    @PostMapping("/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activate or deactivate a user (admin only).")
    public UserDetail setActive(@PathVariable Long id, @RequestParam boolean value) {
        return Mappers.toDetail(userService.setActive(id, value));
    }

    @PostMapping("/{id}/password")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Reset another user's password (admin only).")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id,
                                              @Valid @RequestBody ChangePasswordRequest req) {
        userService.resetPassword(id, req);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/me/password")
    @Operation(summary = "Change the current user's password.")
    public ResponseEntity<Void> changeOwnPassword(@Valid @RequestBody OwnPasswordChangeRequest req) {
        userService.changeOwnPassword(req);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/technicians")
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN')")
    @Operation(summary = "List active technicians (for assignment dropdowns).")
    public List<UserSummary> technicians() {
        return userRepository.findActiveTechnicians().stream().map(Mappers::toSummary).toList();
    }
}
