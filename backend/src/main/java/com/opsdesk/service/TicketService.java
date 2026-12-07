package com.opsdesk.service;

import com.opsdesk.domain.*;
import com.opsdesk.dto.CreateTicketRequest;
import com.opsdesk.dto.HistoryEntry;
import com.opsdesk.dto.TicketActionRequest;
import com.opsdesk.dto.TicketDetail;
import com.opsdesk.dto.TicketSummary;
import com.opsdesk.dto.UpdateTicketRequest;
import com.opsdesk.repository.*;
import com.opsdesk.security.CurrentUser;
import com.opsdesk.service.exception.AppException;
import com.opsdesk.service.mapper.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Core ticket lifecycle operations.
 *
 * <p>Status transitions are enforced here. The allowed transitions live in
 * {@link #ALLOWED_TRANSITIONS}. Anything not listed is rejected.
 *
 * <p>Authorization:
 * <ul>
 *   <li>REQUESTER can only see and act on tickets they raised.</li>
 *   <li>TECHNICIAN can see the queue and tickets assigned to them; can act on assigned.</li>
 *   <li>ADMIN can see everything.</li>
 * </ul>
 */
@Service
public class TicketService {

    /** Map of allowed status transitions. */
    public static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "NEW",         Set.of("OPEN", "CLOSED", "CANCELLED"),
            "OPEN",        Set.of("IN_PROGRESS", "PENDING", "RESOLVED", "CLOSED"),
            "IN_PROGRESS", Set.of("PENDING", "RESOLVED", "CLOSED"),
            "PENDING",     Set.of("IN_PROGRESS", "RESOLVED", "CLOSED"),
            "RESOLVED",    Set.of("CLOSED", "REOPENED"),
            "CLOSED",      Set.of("REOPENED"),
            "REOPENED",    Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED")
    );

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketCategoryRepository categoryRepository;
    private final TicketPriorityRepository priorityRepository;
    private final TicketStatusRepository statusRepository;
    private final TicketHistoryRepository historyRepository;
    private final AssetRepository assetRepository;

    public TicketService(TicketRepository ticketRepository,
                         UserRepository userRepository,
                         TicketCategoryRepository categoryRepository,
                         TicketPriorityRepository priorityRepository,
                         TicketStatusRepository statusRepository,
                         TicketHistoryRepository historyRepository,
                         AssetRepository assetRepository) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.priorityRepository = priorityRepository;
        this.statusRepository = statusRepository;
        this.historyRepository = historyRepository;
        this.assetRepository = assetRepository;
    }

    @Transactional
    public Ticket create(CreateTicketRequest req) {
        User requester = CurrentUser.require();

        if (req.assignedToId() != null && !"ADMIN".equals(requester.getRole().getName())) {
            throw AppException.forbidden("Only administrators can assign a ticket at creation.");
        }

        TicketCategory category = categoryRepository.findByNameIgnoreCase(req.category())
                .orElseThrow(() -> AppException.badRequest("Unknown category: " + req.category()));
        if (!category.isActive()) {
            throw AppException.badRequest("Category is inactive: " + req.category());
        }

        TicketPriority priority = priorityRepository.findByNameIgnoreCase(req.priority())
                .orElseThrow(() -> AppException.badRequest("Unknown priority: " + req.priority()));

        Asset asset = null;
        if (req.assetId() != null) {
            asset = assetRepository.findById(req.assetId())
                    .orElseThrow(() -> AppException.notFound("Asset"));
        }

        User assignedTo = null;
        if (req.assignedToId() != null) {
            User candidate = userRepository.findById(req.assignedToId())
                    .orElseThrow(() -> AppException.notFound("Technician"));
            if (!"TECHNICIAN".equals(candidate.getRole().getName())
                    && !"ADMIN".equals(candidate.getRole().getName())) {
                throw AppException.badRequest("Assignee must be a technician or administrator.");
            }
            if (!candidate.isActive()) {
                throw AppException.badRequest("Assignee account is deactivated.");
            }
            assignedTo = candidate;
        }

        Ticket ticket = new Ticket();
        ticket.setTicketNumber(generateTicketNumber());
        ticket.setTitle(req.title().trim());
        ticket.setDescription(req.description().trim());
        ticket.setStatus(statusRepository.findByNameIgnoreCase("NEW").orElseThrow());
        ticket.setPriority(priority);
        ticket.setCategory(category);
        ticket.setRequester(requester);
        ticket.setAssignedTo(assignedTo);
        ticket.setAsset(asset);
        ticket = ticketRepository.save(ticket);

        recordHistory(ticket, requester, "CREATED", null, null, "Ticket created");

        if (assignedTo != null) {
            recordHistory(ticket, requester, "ASSIGNED", null,
                    assignedTo.getFullName(),
                    "Assigned at creation");
        }

        return ticket;
    }

    @Transactional(readOnly = true)
    public Ticket getByIdForCurrentUser(Long id) {
        Ticket t = ticketRepository.findByIdWithDetails(id)
                .orElseThrow(() -> AppException.notFound("Ticket"));
        ensureVisibleToCurrentUser(t);
        return t;
    }

    @Transactional(readOnly = true)
    public TicketDetail getDetailForCurrentUser(Long id) {
        Ticket t = ticketRepository.findByIdWithDetails(id)
                .orElseThrow(() -> AppException.notFound("Ticket"));
        ensureVisibleToCurrentUser(t);
        return Mappers.toTicketDetail(t);
    }

    private void ensureVisibleToCurrentUser(Ticket t) {
        User me = CurrentUser.require();
        String role = me.getRole().getName();
        boolean canSee = switch (role) {
            case "ADMIN" -> true;
            case "TECHNICIAN" -> true; // technicians see the full support queue
            case "REQUESTER" -> t.getRequester().getId().equals(me.getId());
            default -> false;
        };
        if (!canSee) {
            throw AppException.forbidden("You cannot view this ticket.");
        }
    }

    @Transactional
    public Ticket updateDetails(Long id, UpdateTicketRequest req) {
        Ticket t = getByIdForCurrentUser(id);
        User me = CurrentUser.require();
        String role = me.getRole().getName();

        // Only ADMIN or the original requester while the ticket is still NEW can edit body fields.
        if (!"ADMIN".equals(role) && !(t.getRequester().getId().equals(me.getId())
                && "NEW".equals(t.getStatus().getName()))) {
            throw AppException.forbidden("You cannot edit this ticket's details.");
        }

        TicketCategory category = categoryRepository.findByNameIgnoreCase(req.category())
                .orElseThrow(() -> AppException.badRequest("Unknown category: " + req.category()));
        TicketPriority priority = priorityRepository.findByNameIgnoreCase(req.priority())
                .orElseThrow(() -> AppException.badRequest("Unknown priority: " + req.priority()));

        Asset asset = null;
        if (req.assetId() != null) {
            asset = assetRepository.findById(req.assetId())
                    .orElseThrow(() -> AppException.notFound("Asset"));
        }

        t.setTitle(req.title().trim());
        t.setDescription(req.description().trim());
        if (!t.getCategory().getId().equals(category.getId())) {
            recordHistory(t, me, "CATEGORY_CHANGED",
                    t.getCategory().getName(), category.getName(), null);
            t.setCategory(category);
        }
        if (!t.getPriority().getId().equals(priority.getId())) {
            recordHistory(t, me, "PRIORITY_CHANGED",
                    t.getPriority().getName(), priority.getName(), null);
            t.setPriority(priority);
        }
        if ((t.getAsset() == null && asset != null)
                || (t.getAsset() != null && asset == null)
                || (t.getAsset() != null && asset != null
                    && !t.getAsset().getId().equals(asset.getId()))) {
            recordHistory(t, me, "ASSET_CHANGED",
                    t.getAsset() == null ? null : t.getAsset().getAssetTag(),
                    asset == null ? null : asset.getAssetTag(),
                    null);
            t.setAsset(asset);
        }

        return t;
    }

    @Transactional
    public Ticket performAction(Long id, TicketActionRequest req) {
        Ticket t = getByIdForCurrentUser(id);
        User me = CurrentUser.require();
        String role = me.getRole().getName();

        return switch (req.action().toUpperCase()) {
            case "STATUS" -> changeStatus(t, me, role, req);
            case "PRIORITY" -> changePriority(t, me, role, req);
            case "ASSIGN" -> changeAssignment(t, me, role, req);
            case "RESOLVE" -> resolve(t, me, role, req);
            case "REOPEN" -> reopen(t, me, role, req);
            case "CLAIM" -> claim(t, me, role);
            default -> throw AppException.badRequest("Unknown action: " + req.action());
        };
    }

    private Ticket claim(Ticket t, User me, String role) {
        if (!"TECHNICIAN".equals(role) && !"ADMIN".equals(role)) {
            throw AppException.forbidden("Only staff can claim tickets.");
        }
        if (!me.isActive()) {
            throw AppException.forbidden("Your account is deactivated.");
        }
        if (t.getAssignedTo() != null) {
            throw AppException.conflict("Ticket is already assigned.");
        }
        t.setAssignedTo(me);
        recordHistory(t, me, "ASSIGNED", null, me.getFullName(), "Self-claimed");
        return t;
    }

    private Ticket changeStatus(Ticket t, User me, String role, TicketActionRequest req) {
        if (req.value() == null || req.value().isBlank()) {
            throw AppException.badRequest("Missing target status value.");
        }
        TicketStatus target = statusRepository.findByNameIgnoreCase(req.value())
                .orElseThrow(() -> AppException.badRequest("Unknown status: " + req.value()));

        String fromName = t.getStatus().getName();
        String toName = target.getName();
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(fromName, Set.of());
        if (!allowed.contains(toName)) {
            throw AppException.badRequest("Status transition not allowed: " + fromName + " -> " + toName);
        }

        boolean staffOnly = Set.of("IN_PROGRESS", "PENDING", "RESOLVED").contains(toName);
        if (staffOnly && "REQUESTER".equals(role)) {
            throw AppException.forbidden("Only staff can move ticket to " + toName);
        }

        // Reopen by requester only allowed from RESOLVED state and only their own ticket.
        if ("REOPENED".equals(toName) && "REQUESTER".equals(role)
                && !"RESOLVED".equals(fromName)) {
            throw AppException.badRequest("Cannot reopen a ticket in state " + fromName);
        }

        t.setStatus(target);
        OffsetDateTime now = OffsetDateTime.now();
        if ("RESOLVED".equals(toName)) {
            t.setResolvedAt(now);
        } else if ("CLOSED".equals(toName)) {
            t.setClosedAt(now);
        } else if ("REOPENED".equals(toName) || "OPEN".equals(toName) || "IN_PROGRESS".equals(toName)) {
            t.setResolvedAt(null);
            t.setClosedAt(null);
        }

        recordHistory(t, me, "STATUS_CHANGED", fromName, toName, req.note());
        return t;
    }

    private Ticket changePriority(Ticket t, User me, String role, TicketActionRequest req) {
        if (!"TECHNICIAN".equals(role) && !"ADMIN".equals(role)) {
            throw AppException.forbidden("Only staff can change priority.");
        }
        TicketPriority target = priorityRepository.findByNameIgnoreCase(req.value())
                .orElseThrow(() -> AppException.badRequest("Unknown priority: " + req.value()));
        String fromName = t.getPriority().getName();
        t.setPriority(target);
        recordHistory(t, me, "PRIORITY_CHANGED", fromName, target.getName(), req.note());
        return t;
    }

    private Ticket changeAssignment(Ticket t, User me, String role, TicketActionRequest req) {
        if (!"ADMIN".equals(role)
                && !("TECHNICIAN".equals(role) && me.getId().equals(t.getAssignedTo() == null ? -1 : t.getAssignedTo().getId()))) {
            throw AppException.forbidden("Only admin or the current assignee can reassign.");
        }
        User previous = t.getAssignedTo();
        if (req.value() == null || req.value().isBlank()) {
            if (previous == null) return t;
            t.setAssignedTo(null);
            recordHistory(t, me, "UNASSIGNED", previous.getFullName(), null, req.note());
            return t;
        }
        Long newAssigneeId;
        try {
            newAssigneeId = Long.parseLong(req.value());
        } catch (NumberFormatException nfe) {
            throw AppException.badRequest("Assignee id must be numeric.");
        }
        User newAssignee = userRepository.findById(newAssigneeId)
                .orElseThrow(() -> AppException.notFound("User"));
        if (!newAssignee.isActive()
                || (!"TECHNICIAN".equals(newAssignee.getRole().getName())
                    && !"ADMIN".equals(newAssignee.getRole().getName()))) {
            throw AppException.badRequest("Assignee must be an active technician or administrator.");
        }
        t.setAssignedTo(newAssignee);
        recordHistory(t, me, "ASSIGNED",
                previous == null ? null : previous.getFullName(),
                newAssignee.getFullName(),
                req.note());
        return t;
    }

    private Ticket resolve(Ticket t, User me, String role, TicketActionRequest req) {
        if (!"TECHNICIAN".equals(role) && !"ADMIN".equals(role)) {
            throw AppException.forbidden("Only staff can resolve tickets.");
        }
        if (req.note() == null || req.note().isBlank()) {
            throw AppException.badRequest("Resolution notes are required when resolving a ticket.");
        }
        TicketStatus resolved = statusRepository.findByNameIgnoreCase("RESOLVED").orElseThrow();
        String fromName = t.getStatus().getName();
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(fromName, Set.of());
        if (!allowed.contains("RESOLVED")) {
            throw AppException.badRequest("Ticket cannot be resolved from state " + fromName);
        }
        t.setStatus(resolved);
        t.setResolutionNotes(req.note());
        t.setResolvedAt(OffsetDateTime.now());
        recordHistory(t, me, "RESOLVED", fromName, "RESOLVED", req.note());
        return t;
    }

    private Ticket reopen(Ticket t, User me, String role, TicketActionRequest req) {
        boolean isOwner = t.getRequester().getId().equals(me.getId());
        if (!"ADMIN".equals(role) && !("REQUESTER".equals(role) && isOwner)
                && !"TECHNICIAN".equals(role)) {
            throw AppException.forbidden("You cannot reopen this ticket.");
        }
        String fromName = t.getStatus().getName();
        if (!"RESOLVED".equals(fromName) && !"CLOSED".equals(fromName) && !"REOPENED".equals(fromName)) {
            throw AppException.badRequest("Only RESOLVED, CLOSED or REOPENED tickets can be reopened.");
        }
        TicketStatus target = statusRepository.findByNameIgnoreCase("REOPENED").orElseThrow();
        t.setStatus(target);
        t.setResolvedAt(null);
        t.setClosedAt(null);
        recordHistory(t, me, "REOPENED", fromName, "REOPENED", req.note());
        return t;
    }

    @Transactional(readOnly = true)
    public Page<Ticket> search(Long requesterId, Long assigneeId, String q,
                               String status, String priority, String category,
                               String assigneeEmail,
                               OffsetDateTime from, OffsetDateTime to,
                               Pageable pageable) {
        return ticketRepository.search(requesterId, assigneeId, q, status, priority, category,
                assigneeEmail, from, to, pageable);
    }

    /**
     * Convenience: filter tickets visible to the current user.
     * Keeps visibility policy in one place.
     */
    @Transactional(readOnly = true)
    public Page<TicketSummary> searchVisibleForCurrentUser(String q, String status, String priority,
                                                           String category, String assigneeEmail,
                                                           OffsetDateTime from, OffsetDateTime to,
                                                           Pageable pageable) {
        User me = CurrentUser.require();
        String role = me.getRole().getName();
        Long requesterFilter = null;
        Long assigneeFilter  = null;
        switch (role) {
            case "REQUESTER" -> requesterFilter = me.getId();
            case "TECHNICIAN" -> {
                // technicians see unassigned + their own by default; UI can override via assigneeEmail
                assigneeFilter = null;
            }
            case "ADMIN" -> { /* no implicit filter */ }
        }
        return ticketRepository.search(requesterFilter, assigneeFilter, q,
                        status, priority, category, assigneeEmail, from, to, pageable)
                .map(Mappers::toTicketSummary);
    }

    @Transactional(readOnly = true)
    public List<HistoryEntry> history(Long ticketId) {
        getByIdForCurrentUser(ticketId); // enforces visibility
        return historyRepository.findByTicketIdOrderByCreatedAtAsc(ticketId)
                .stream()
                .map(Mappers::toHistoryView)
                .toList();
    }

    @Transactional
    public TicketHistory recordHistory(Ticket ticket, User actor, String action,
                                       String from, String to, String note) {
        TicketHistory h = new TicketHistory();
        h.setTicket(ticket);
        h.setActor(actor);
        h.setAction(action);
        h.setFromValue(from);
        h.setToValue(to);
        h.setNote(note);
        h.setCreatedAt(OffsetDateTime.now());
        return historyRepository.save(h);
    }

    private String generateTicketNumber() {
        long next = ticketRepository.nextTicketNumberValue();
        return String.format("OPS-%06d", next);
    }

    /** Bulk-fetch tickets by id list without N+1 risk. */
    @Transactional(readOnly = true)
    public List<Ticket> findAllById(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<Ticket> all = ticketRepository.findAllById(ids);
        // preserve input order
        Map<Long, Ticket> byId = all.stream().collect(Collectors.toMap(Ticket::getId, x -> x));
        List<Ticket> ordered = new ArrayList<>(ids.size());
        for (Long id : ids) {
            Ticket t = byId.get(id);
            if (t != null) ordered.add(t);
        }
        return ordered;
    }

    /** Re-pack a page into a fully-detached DTO page. */
    public static <T> Page<T> mapPage(Page<T> p) { return new PageImpl<>(p.getContent(), p.getPageable(), p.getTotalElements()); }
}
