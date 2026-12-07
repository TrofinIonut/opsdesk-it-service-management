package com.opsdesk.dto;

public record TicketDetail(
        Long id,
        String ticketNumber,
        String title,
        String description,
        String status,
        String priority,
        String category,
        Long requesterId,
        String requesterName,
        Long assignedToId,
        String assignedToName,
        Long assetId,
        String assetTag,
        String assetName,
        String resolutionNotes,
        String createdAt,
        String updatedAt,
        String resolvedAt,
        String closedAt
) {}
