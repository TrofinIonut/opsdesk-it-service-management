package com.opsdesk.dto;

public record CategorySummary(
        Long id,
        String name,
        String description,
        boolean active
) {}
