package com.opsdesk.repository;

import com.opsdesk.domain.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TicketStatusRepository extends JpaRepository<TicketStatus, Long> {
    Optional<TicketStatus> findByNameIgnoreCase(String name);
}
