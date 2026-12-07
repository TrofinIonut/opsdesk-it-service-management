package com.opsdesk.dto;

public record AssetSummary(
        Long id,
        String name,
        String assetTag,
        String assetType,
        String manufacturer,
        String model,
        String status,
        Long assignedUserId,
        String assignedUserName
) {}
