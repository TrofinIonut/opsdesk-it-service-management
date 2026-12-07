package com.opsdesk.repository;

import com.opsdesk.domain.TicketCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TicketCategoryRepository extends JpaRepository<TicketCategory, Long> {
    List<TicketCategory> findAllByActiveTrueOrderByName();
    Optional<TicketCategory> findByNameIgnoreCase(String name);
}
