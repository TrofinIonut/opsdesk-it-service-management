package com.opsdesk.service;

import com.opsdesk.domain.*;
import com.opsdesk.dto.CreateCommentRequest;
import com.opsdesk.repository.TicketCommentRepository;
import com.opsdesk.security.OpsUserDetailsService;
import com.opsdesk.security.UserPrincipal;
import com.opsdesk.service.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketCommentServiceTest {

    @Mock TicketCommentRepository commentRepository;
    @Mock TicketService ticketService;

    @InjectMocks TicketCommentService service;

    private User requester;
    private User tech;

    @BeforeEach
    void setUp() {
        requester = makeUser(1L, "user@opsdesk.local", "Riley", "REQUESTER");
        tech      = makeUser(2L, "tech@opsdesk.local", "Theo",  "TECHNICIAN");
    }

    @AfterEach
    void tearDown() { SecurityContextHolder.clearContext(); }

    private void loginAs(User u) {
        OpsUserDetailsService.OpsUserDetails details = new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(u));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, "x", details.getAuthorities()));
    }

    @Test
    void requesterCannotPostInternalNote() {
        loginAs(requester);
        when(ticketService.getByIdForCurrentUser(10L)).thenReturn(makeTicket(10L));
        CreateCommentRequest req = new CreateCommentRequest("I'm sneaky", true);
        assertThatThrownBy(() -> service.add(10L, req))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Only staff");
    }

    @Test
    void staffCanPostInternalNote() {
        loginAs(tech);
        Ticket t = makeTicket(10L);
        when(ticketService.getByIdForCurrentUser(10L)).thenReturn(t);
        when(ticketService.recordHistory(any(), any(), any(), any(), any(), any())).thenReturn(null);
        when(commentRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        CreateCommentRequest req = new CreateCommentRequest("internal note", true);
        TicketComment c = service.add(10L, req);
        assertThat(c.isInternalNote()).isTrue();
    }

    @Test
    void listVisible_hidesInternalNotesFromRequester() {
        loginAs(requester);
        when(ticketService.getByIdForCurrentUser(10L)).thenReturn(makeTicket(10L));

        TicketComment publicNote = makeComment(1L, "hi", false);
        TicketComment internalNote = makeComment(2L, "secret", true);
        when(commentRepository.findByTicketIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of(publicNote, internalNote));

        List<TicketComment> visible = service.listVisible(10L);
        assertThat(visible).hasSize(1);
        assertThat(visible.get(0).isInternalNote()).isFalse();
    }

    @Test
    void listVisible_returnsEverythingToStaff() {
        loginAs(tech);
        when(ticketService.getByIdForCurrentUser(10L)).thenReturn(makeTicket(10L));
        TicketComment publicNote = makeComment(1L, "hi", false);
        TicketComment internalNote = makeComment(2L, "secret", true);
        when(commentRepository.findByTicketIdOrderByCreatedAtAsc(10L))
                .thenReturn(List.of(publicNote, internalNote));

        List<TicketComment> visible = service.listVisible(10L);
        assertThat(visible).hasSize(2);
    }

    // ---- fixtures --------------------------------------------------------

    private User makeUser(Long id, String email, String name, String roleName) {
        Role r = new Role();
        r.setId((long) roleName.hashCode());
        r.setName(roleName);
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName(name);
        u.setRole(r);
        u.setActive(true);
        u.setPasswordHash("x");
        return u;
    }

    private Ticket makeTicket(Long id) {
        Ticket t = new Ticket();
        t.setId(id);
        t.setTicketNumber("OPS-" + id);
        t.setTitle("x");
        t.setDescription("y");
        t.setRequester(requester);
        t.setCreatedAt(OffsetDateTime.now());
        return t;
    }

    private TicketComment makeComment(Long id, String body, boolean internal) {
        TicketComment c = new TicketComment();
        c.setId(id);
        c.setAuthor(tech);
        c.setBody(body);
        c.setInternalNote(internal);
        c.setCreatedAt(OffsetDateTime.now());
        return c;
    }
}
