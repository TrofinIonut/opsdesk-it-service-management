package com.opsdesk.dto;

public record AssetDetail(
        Long id,
        String name,
        String assetTag,
        String assetType,
        String manufacturer,
        String model,
        String status,
        Long assignedUserId,
        String assignedUserName,
        String purchaseDate,
        String notes,
        String createdAt,
        String updatedAt
) {}
