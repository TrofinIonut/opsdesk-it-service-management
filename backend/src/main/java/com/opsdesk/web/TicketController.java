package com.opsdesk.web;

import com.opsdesk.domain.Ticket;
import com.opsdesk.dto.*;
import com.opsdesk.repository.TicketCommentRepository;
import com.opsdesk.service.TicketCommentService;
import com.opsdesk.service.TicketService;
import com.opsdesk.service.mapper.Mappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/tickets")
@SecurityRequirement(name = "cookieAuth")
@Tag(name = "Tickets", description = "Create, search and act on tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketCommentService commentService;
    private final TicketCommentRepository commentRepository;

    public TicketController(TicketService ticketService,
                            TicketCommentService commentService,
                            TicketCommentRepository commentRepository) {
        this.ticketService = ticketService;
        this.commentService = commentService;
        this.commentRepository = commentRepository;
    }

    @GetMapping
    @Operation(summary = "Search tickets (role-aware visibility).")
    public PageResponse<TicketSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String assigneeEmail,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime createdTo,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {

        Sort sortSpec = parseSort(sort);
        Page<TicketSummary> result = ticketService.searchVisibleForCurrentUser(
                q, status, priority, category, assigneeEmail,
                createdFrom, createdTo,
                PageRequest.of(page, size, sortSpec));
        return PageResponse.of(result.getContent(), page, size, result.getTotalElements());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get ticket details.")
    public TicketDetail get(@PathVariable Long id) {
        return ticketService.getDetailForCurrentUser(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('REQUESTER','TECHNICIAN','ADMIN')")
    @Operation(summary = "Create a new ticket.")
    public ResponseEntity<TicketDetail> create(@Valid @RequestBody CreateTicketRequest req) {
        Ticket t = ticketService.create(req);
        return ResponseEntity.status(201).body(Mappers.toTicketDetail(t));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('REQUESTER','TECHNICIAN','ADMIN')")
    @Operation(summary = "Update title/description/category/priority/asset.")
    public TicketDetail update(@PathVariable Long id, @Valid @RequestBody UpdateTicketRequest req) {
        return Mappers.toTicketDetail(ticketService.updateDetails(id, req));
    }

    @PostMapping("/{id}/actions")
    @Operation(summary = "Perform an action (STATUS/PRIORITY/ASSIGN/RESOLVE/REOPEN/CLAIM).")
    public TicketDetail action(@PathVariable Long id, @Valid @RequestBody TicketActionRequest req) {
        return Mappers.toTicketDetail(ticketService.performAction(id, req));
    }

    @GetMapping("/{id}/comments")
    @Operation(summary = "List visible comments (internal notes hidden from requesters).")
    public List<CommentView> comments(@PathVariable Long id) {
        return commentService.listVisible(id).stream().map(Mappers::toCommentView).toList();
    }

    @PostMapping("/{id}/comments")
    @Operation(summary = "Add a public comment or internal note.")
    public ResponseEntity<CommentView> addComment(@PathVariable Long id,
                                                  @Valid @RequestBody CreateCommentRequest req) {
        var saved = commentService.add(id, req);
        return ResponseEntity.status(201).body(Mappers.toCommentView(saved));
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "List the structured activity history for a ticket.")
    public List<HistoryEntry> history(@PathVariable Long id) {
        return ticketService.history(id);
    }

    private static Sort parseSort(String raw) {
        if (raw == null || raw.isBlank()) return Sort.by(Sort.Direction.DESC, "createdAt");
        String[] parts = raw.split(",");
        String field = parts[0].trim();
        Sort.Direction dir = (parts.length > 1 && "asc".equalsIgnoreCase(parts[1].trim()))
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        // Whitelist sortable fields to avoid leaking internal ones.
        return switch (field) {
            case "createdAt", "updatedAt", "title", "ticketNumber" -> Sort.by(dir, field);
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
    }
}
