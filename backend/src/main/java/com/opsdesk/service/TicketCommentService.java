package com.opsdesk.service;

import com.opsdesk.domain.Ticket;
import com.opsdesk.domain.TicketComment;
import com.opsdesk.domain.User;
import com.opsdesk.dto.CreateCommentRequest;
import com.opsdesk.repository.TicketCommentRepository;
import com.opsdesk.security.CurrentUser;
import com.opsdesk.service.exception.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Adds comments and enforces visibility of internal notes.
 */
@Service
public class TicketCommentService {

    private final TicketCommentRepository commentRepository;
    private final TicketService ticketService;

    public TicketCommentService(TicketCommentRepository commentRepository,
                                TicketService ticketService) {
        this.commentRepository = commentRepository;
        this.ticketService = ticketService;
    }

    @Transactional
    public TicketComment add(Long ticketId, CreateCommentRequest req) {
        Ticket ticket = ticketService.getByIdForCurrentUser(ticketId);
        User me = CurrentUser.require();

        if (req.internal() && !"TECHNICIAN".equals(me.getRole().getName())
                && !"ADMIN".equals(me.getRole().getName())) {
            throw AppException.forbidden("Only staff can post internal notes.");
        }

        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(me);
        comment.setBody(req.body().trim());
        comment.setInternalNote(req.internal());

        TicketComment saved = commentRepository.save(comment);
        ticketService.recordHistory(ticket, me,
                req.internal() ? "INTERNAL_NOTE" : "COMMENT_ADDED",
                null, null, null);
        return saved;
    }

    /**
     * Comments are filtered: requesters never see internal notes.
     */
    @Transactional(readOnly = true)
    public List<TicketComment> listVisible(Long ticketId) {
        // getByIdForCurrentUser enforces ticket visibility.
        ticketService.getByIdForCurrentUser(ticketId);
        User me = CurrentUser.require();
        boolean isStaff = "TECHNICIAN".equals(me.getRole().getName())
                || "ADMIN".equals(me.getRole().getName());
        return commentRepository.findByTicketIdOrderByCreatedAtAsc(ticketId).stream()
                .filter(c -> isStaff || !c.isInternalNote())
                .toList();
    }
}
