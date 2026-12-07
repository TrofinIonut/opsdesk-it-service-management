package com.opsdesk.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Email @NotBlank @Size(max = 180) String email,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Pattern(regexp = "^(REQUESTER|TECHNICIAN|ADMIN)$") String role,
        @NotNull Boolean active
) {}
