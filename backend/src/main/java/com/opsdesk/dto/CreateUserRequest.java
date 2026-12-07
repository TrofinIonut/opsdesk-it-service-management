package com.opsdesk.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @Email @NotBlank @Size(max = 180) String email,
        @NotBlank @Size(max = 120) String fullName,
        @NotBlank @Pattern(regexp = "^(REQUESTER|TECHNICIAN|ADMIN)$") String role,
        @NotBlank
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
                 message = "must be at least 8 characters and contain a letter and a digit")
        String password
) {}
