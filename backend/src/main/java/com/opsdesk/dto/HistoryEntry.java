package com.opsdesk.dto;

public record HistoryEntry(
        Long id,
        Long actorId,
        String actorName,
        String action,
        String fromValue,
        String toValue,
        String note,
        String createdAt
) {}
