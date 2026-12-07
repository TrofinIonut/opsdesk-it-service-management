package com.opsdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(min = 10, max = 8000) String description,
        @NotBlank String category,   // category name
        @NotBlank String priority,   // priority name
        Long assetId,
        Long assignedToId
) {}
