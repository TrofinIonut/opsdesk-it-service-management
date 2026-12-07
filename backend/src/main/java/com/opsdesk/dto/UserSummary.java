package com.opsdesk.dto;

public record UserSummary(
        Long id,
        String email,
        String fullName,
        String role,
        boolean active
) {}
