package com.opsdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record OwnPasswordChangeRequest(
        @NotBlank String currentPassword,
        @NotBlank
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,}$",
                 message = "must be at least 8 characters and contain a letter and a digit")
        String newPassword
) {}
