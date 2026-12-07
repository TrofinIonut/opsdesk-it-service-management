package com.opsdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateTicketRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(min = 10, max = 8000) String description,
        @NotBlank String category,
        @NotBlank String priority,
        Long assetId
) {}
