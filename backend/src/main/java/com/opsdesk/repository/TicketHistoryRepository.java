package com.opsdesk.repository;

import com.opsdesk.domain.TicketHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketHistoryRepository extends JpaRepository<TicketHistory, Long> {
    @EntityGraph(attributePaths = {"actor", "actor.role"})
    List<TicketHistory> findByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
