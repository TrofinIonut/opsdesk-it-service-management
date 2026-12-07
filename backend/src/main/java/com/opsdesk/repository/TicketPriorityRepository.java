package com.opsdesk.repository;

import com.opsdesk.domain.TicketPriority;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TicketPriorityRepository extends JpaRepository<TicketPriority, Long> {
    Optional<TicketPriority> findByNameIgnoreCase(String name);
}
