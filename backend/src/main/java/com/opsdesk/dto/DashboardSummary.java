package com.opsdesk.dto;

import java.util.List;
import java.util.Map;

public record DashboardSummary(
        // counts
        long openTickets,
        long resolvedOrClosedTickets,
        long unassignedOpenTickets,
        // list of {label, value}
        List<NameCount> byPriority,
        List<NameCount> byCategory,
        List<TechnicianLoad> technicianWorkload,
        // avg resolution in hours (null if no data yet)
        Double avgResolutionHoursLast30d,
        Map<String, Long> myQueue
) {

    public record NameCount(String name, long value) {}
    public record TechnicianLoad(Long technicianId, String fullName, long openCount) {}
}
