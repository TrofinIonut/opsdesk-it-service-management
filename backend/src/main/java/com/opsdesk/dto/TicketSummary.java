package com.opsdesk.dto;

public record TicketSummary(
        Long id,
        String ticketNumber,
        String title,
        String status,
        String priority,
        String category,
        Long requesterId,
        String requesterName,
        Long assignedToId,
        String assignedToName,
        Long assetId,
        String createdAt,
        String updatedAt
) {}
