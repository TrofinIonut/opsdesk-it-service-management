package com.opsdesk.dto;

public record UserDetail(
        Long id,
        String email,
        String fullName,
        String role,
        boolean active,
        String createdAt,
        String updatedAt
) {}
