package com.opsdesk.repository;

import com.opsdesk.domain.Ticket;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {

    @Query(value = "SELECT nextval('ops_ticket_number_seq')", nativeQuery = true)
    long nextTicketNumberValue();

    @EntityGraph(attributePaths = {
            "status", "priority", "category", "requester", "requester.role",
            "assignedTo", "assignedTo.role", "asset"
    })
    @Query("SELECT t FROM Ticket t WHERE t.id = :id")
    Optional<Ticket> findByIdWithDetails(@Param("id") Long id);

    /**
     * Search tickets with role-aware visibility and filtering.
     *
     * @param requesterId requester id (used for REQUESTER visibility)
     * @param assigneeId  assigned technician id (used for TECHNICIAN default queue)
     * @param q           free-text search on ticketNumber + title
     * @param statusName  status name filter
     * @param priorityName priority name filter
     * @param categoryName category name filter
     * @param assigneeEmail exact email of the assigned technician (admin view)
     * @param createdFrom inclusive lower bound on created_at
     * @param createdTo   inclusive upper bound on created_at
     */
    @EntityGraph(attributePaths = {"status", "priority", "category", "requester", "assignedTo", "asset"})
    @Query("""
        SELECT DISTINCT t FROM Ticket t
        LEFT JOIN t.assignedTo a
        LEFT JOIN t.requester r
        WHERE (:requesterId IS NULL OR t.requester.id = :requesterId)
          AND (:assigneeId IS NULL OR t.assignedTo.id = :assigneeId)
          AND (:q IS NULL OR :q = '' OR LOWER(t.ticketNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                                    OR LOWER(t.title) LIKE LOWER(CONCAT('%', :q, '%')))
          AND (:statusName   IS NULL OR t.status.name   = :statusName)
          AND (:priorityName IS NULL OR t.priority.name = :priorityName)
          AND (:categoryName IS NULL OR t.category.name = :categoryName)
          AND (:assigneeEmail IS NULL
               OR (:assigneeEmail = '__unassigned__' AND a.id IS NULL)
               OR (:assigneeEmail <> '__unassigned__' AND a.email = :assigneeEmail))
          AND t.createdAt >= COALESCE(:createdFrom, t.createdAt)
          AND t.createdAt <= COALESCE(:createdTo, t.createdAt)
        """)
    Page<Ticket> search(@Param("requesterId") Long requesterId,
                        @Param("assigneeId") Long assigneeId,
                        @Param("q") String q,
                        @Param("statusName") String statusName,
                        @Param("priorityName") String priorityName,
                        @Param("categoryName") String categoryName,
                        @Param("assigneeEmail") String assigneeEmail,
                        @Param("createdFrom") OffsetDateTime createdFrom,
                        @Param("createdTo") OffsetDateTime createdTo,
                        Pageable pageable);

    @Query("SELECT t FROM Ticket t WHERE t.ticketNumber = :number")
    Optional<Ticket> findByTicketNumber(@Param("number") String number);

    boolean existsByAsset_Id(Long assetId);

    /**
     * Count tickets for dashboard widgets. All counts are over actual DB rows,
     * never hardcoded.
     */
    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.assignedTo.id = :assigneeId AND t.status.name NOT IN ('RESOLVED','CLOSED')")
    long countOpenForAssignee(@Param("assigneeId") Long assigneeId);

    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.assignedTo IS NULL AND t.status.name NOT IN ('RESOLVED','CLOSED')")
    long countUnassignedOpen();

    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.requester.id = :requesterId")
    long countByRequester(@Param("requesterId") Long requesterId);

    @Query("""
        SELECT COUNT(t) FROM Ticket t
        WHERE t.priority.name = :priorityName AND t.status.name NOT IN ('RESOLVED','CLOSED')
        """)
    long countOpenByPriority(@Param("priorityName") String priorityName);

    @Query("""
        SELECT COUNT(t) FROM Ticket t
        WHERE t.status.name IN ('RESOLVED','CLOSED')
          AND t.resolvedAt IS NOT NULL AND t.resolvedAt >= :from
        """)
    long countResolvedSince(@Param("from") OffsetDateTime from);

    /**
     * Average resolution time in seconds for tickets resolved within the given window.
     *
     * The metric is defined as: average duration (resolved_at - created_at) for tickets
     * whose resolved_at falls within :from..now. Only tickets with a valid, non-negative
     * resolution duration (resolved_at >= created_at) are included. Unresolved tickets and
     * tickets with missing or invalid resolution timestamps are excluded.
     */
    @Query(value = """
        SELECT AVG(EXTRACT(EPOCH FROM (resolved_at - created_at)))
        FROM tickets
        WHERE resolved_at IS NOT NULL
          AND resolved_at >= created_at
          AND resolved_at >= :from
        """, nativeQuery = true)
    Double avgResolutionSecondsSince(@Param("from") OffsetDateTime from);

    @Query("""
        SELECT t.priority.name AS priority, COUNT(t) AS total
        FROM Ticket t
        GROUP BY t.priority.name
        """)
    java.util.List<Object[]> countByPriorityRaw();

    @Query("""
        SELECT t.category.name AS category, COUNT(t) AS total
        FROM Ticket t
        GROUP BY t.category.name
        """)
    java.util.List<Object[]> countByCategoryRaw();

    @Query("""
        SELECT t.assignedTo.id, t.assignedTo.fullName, COUNT(t)
        FROM Ticket t
        WHERE t.assignedTo IS NOT NULL AND t.status.name NOT IN ('RESOLVED','CLOSED')
        GROUP BY t.assignedTo.id, t.assignedTo.fullName
        ORDER BY COUNT(t) DESC
        """)
    java.util.List<Object[]> technicianWorkloadRaw();

    @Query("""
        SELECT COUNT(t) FROM Ticket t
        WHERE t.status.name NOT IN ('RESOLVED','CLOSED')
        """)
    long countOpen();

    @Query("""
        SELECT COUNT(t) FROM Ticket t
        WHERE t.status.name IN ('RESOLVED','CLOSED')
        """)
    long countResolvedOrClosed();

    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.requester.id = :requesterId AND t.status.name NOT IN ('RESOLVED','CLOSED')")
    long countOpenForRequester(@Param("requesterId") Long requesterId);

    @Query("SELECT COUNT(t) FROM Ticket t WHERE t.requester.id = :requesterId AND t.status.name IN ('RESOLVED','CLOSED')")
    long countResolvedOrClosedForRequester(@Param("requesterId") Long requesterId);

    @Query("SELECT t.priority.name, COUNT(t) FROM Ticket t WHERE t.requester.id = :requesterId GROUP BY t.priority.name")
    java.util.List<Object[]> countByPriorityForRequester(@Param("requesterId") Long requesterId);

    @Query("SELECT t.category.name, COUNT(t) FROM Ticket t WHERE t.requester.id = :requesterId GROUP BY t.category.name")
    java.util.List<Object[]> countByCategoryForRequester(@Param("requesterId") Long requesterId);

    /**
     * Average resolution time in seconds for tickets resolved within the given window,
     * scoped to a single requester.
     *
     * The metric is defined as: average duration (resolved_at - created_at) for tickets
     * whose resolved_at falls within :from..now. Only tickets with a valid, non-negative
     * resolution duration (resolved_at >= created_at) are included. Unresolved tickets and
     * tickets with missing or invalid resolution timestamps are excluded.
     */
    @Query(value = """
        SELECT AVG(EXTRACT(EPOCH FROM (resolved_at - created_at)))
        FROM tickets
        WHERE requester_id = :requesterId
          AND resolved_at IS NOT NULL
          AND resolved_at >= created_at
          AND resolved_at >= :from
        """, nativeQuery = true)
    Double avgResolutionSecondsByRequesterSince(@Param("requesterId") Long requesterId,
                                               @Param("from") OffsetDateTime from);
}
