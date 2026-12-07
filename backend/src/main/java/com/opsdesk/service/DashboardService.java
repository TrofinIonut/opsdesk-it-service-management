package com.opsdesk.service;

import com.opsdesk.dto.DashboardSummary;
import com.opsdesk.repository.TicketRepository;
import com.opsdesk.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;

/**
 * Aggregates ticket counts for dashboards. Everything is computed from
 * live DB rows — no hardcoded values anywhere.
 */
@Service
public class DashboardService {

    private static final Logger log = LoggerFactory.getLogger(DashboardService.class);

    private final TicketRepository ticketRepository;

    public DashboardService(TicketRepository ticketRepository) {
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummary build() {
        var me = CurrentUser.require();
        boolean requester = "REQUESTER".equals(me.getRole().getName());
        Long requesterId = requester ? me.getId() : null;

        long open = requester
                ? ticketRepository.countOpenForRequester(requesterId)
                : ticketRepository.countOpen();
        long resolved = requester
                ? ticketRepository.countResolvedOrClosedForRequester(requesterId)
                : ticketRepository.countResolvedOrClosed();
        long unassigned = requester ? 0 : ticketRepository.countUnassignedOpen();

        List<DashboardSummary.NameCount> byPriority = new ArrayList<>();
        List<Object[]> priorityRows = requester
                ? ticketRepository.countByPriorityForRequester(requesterId)
                : ticketRepository.countByPriorityRaw();
        for (Object[] row : priorityRows) {
            byPriority.add(new DashboardSummary.NameCount(
                    (String) row[0], ((Number) row[1]).longValue()));
        }
        List<DashboardSummary.NameCount> byCategory = new ArrayList<>();
        List<Object[]> categoryRows = requester
                ? ticketRepository.countByCategoryForRequester(requesterId)
                : ticketRepository.countByCategoryRaw();
        for (Object[] row : categoryRows) {
            byCategory.add(new DashboardSummary.NameCount(
                    (String) row[0], ((Number) row[1]).longValue()));
        }
        List<DashboardSummary.TechnicianLoad> workload = new ArrayList<>();
        List<Object[]> workloadRows = requester ? List.of() : ticketRepository.technicianWorkloadRaw();
        for (Object[] row : workloadRows) {
            workload.add(new DashboardSummary.TechnicianLoad(
                    (Long) row[0], (String) row[1], ((Number) row[2]).longValue()));
        }

        Double avgHours = null;
        OffsetDateTime since = OffsetDateTime.now().minusDays(30);
        Double avgSeconds = requester
                ? ticketRepository.avgResolutionSecondsByRequesterSince(requesterId, since)
                : ticketRepository.avgResolutionSecondsSince(since);
        if (avgSeconds != null) {
            if (avgSeconds < 0) {
                log.warn("Dashboard received negative average resolution seconds ({}) from repository; treating as empty. " +
                        "This indicates invalid ticket timestamps (resolved_at < created_at) in the database.", avgSeconds);
                avgHours = null;
            } else {
                avgHours = avgSeconds / 3600.0;
            }
        }

        Map<String, Long> myQueue = new LinkedHashMap<>();
        if (!requester) {
            myQueue.put("myOpen", ticketRepository.countOpenForAssignee(me.getId()));
            myQueue.put("unassignedOpen", unassigned);
        }
        return new DashboardSummary(open, resolved, unassigned,
                byPriority, byCategory, workload, avgHours, myQueue);
    }
}
