package com.opsdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateAssetRequest(
        @NotBlank @Size(max = 120) String name,
        @NotBlank @Size(max = 64) String assetTag,
        @NotBlank @Size(max = 40) String assetType,
        @Size(max = 80) String manufacturer,
        @Size(max = 80) String model,
        @NotBlank @Size(max = 32) String status,
        Long assignedUserId,
        String purchaseDate,
        @Size(max = 500) String notes
) {}
