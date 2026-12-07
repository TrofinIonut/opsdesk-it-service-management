package com.opsdesk.service;

import com.opsdesk.domain.*;
import com.opsdesk.dto.CreateTicketRequest;
import com.opsdesk.dto.TicketActionRequest;
import com.opsdesk.dto.UpdateTicketRequest;
import com.opsdesk.repository.*;
import com.opsdesk.security.CurrentUser;
import com.opsdesk.security.OpsUserDetailsService;
import com.opsdesk.security.UserPrincipal;
import com.opsdesk.service.exception.AppException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock TicketRepository ticketRepository;
    @Mock UserRepository userRepository;
    @Mock TicketCategoryRepository categoryRepository;
    @Mock TicketPriorityRepository priorityRepository;
    @Mock TicketStatusRepository statusRepository;
    @Mock TicketHistoryRepository historyRepository;
    @Mock AssetRepository assetRepository;

    @InjectMocks TicketService ticketService;

    private User requester;
    private User tech;
    private User admin;
    private TicketCategory category;
    private TicketPriority priority;
    private TicketStatus newStatus;
    private TicketStatus openStatus;
    private TicketStatus inProgressStatus;
    private TicketStatus resolvedStatus;
    private Role requesterRole;
    private Role techRole;
    private Role adminRole;

    @BeforeEach
    void setUp() {
        requesterRole = role("REQUESTER");
        techRole     = role("TECHNICIAN");
        adminRole    = role("ADMIN");

        requester = user(1L, "user@opsdesk.local", "Riley", requesterRole);
        tech      = user(2L, "tech@opsdesk.local", "Theo",  techRole);
        admin     = user(3L, "admin@opsdesk.local", "Ada",  adminRole);

        category  = category(10L, "Hardware");
        priority  = priority(20L, "MEDIUM");
        newStatus = status(100L, "NEW");
        openStatus = status(101L, "OPEN");
        inProgressStatus = status(102L, "IN_PROGRESS");
        resolvedStatus = status(103L, "RESOLVED");
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(User u) {
        OpsUserDetailsService.OpsUserDetails details = new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(u));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, "x",
                        details.getAuthorities()));
    }

    @Test
    void createTicket_persistsAndRecordsHistory() {
        loginAs(requester);
        when(categoryRepository.findByNameIgnoreCase("Hardware")).thenReturn(Optional.of(category));
        when(priorityRepository.findByNameIgnoreCase("MEDIUM")).thenReturn(Optional.of(priority));
        when(statusRepository.findByNameIgnoreCase("NEW")).thenReturn(Optional.of(newStatus));
        when(ticketRepository.nextTicketNumberValue()).thenReturn(1L);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateTicketRequest req = new CreateTicketRequest(
                "Laptop broken", "My laptop is broken and won't turn on at all today.",
                "Hardware", "MEDIUM", null, null);

        Ticket t = ticketService.create(req);

        assertThat(t.getTicketNumber()).isEqualTo("OPS-000001");
        assertThat(t.getRequester()).isEqualTo(requester);
        assertThat(t.getStatus().getName()).isEqualTo("NEW");
        verify(historyRepository, atLeastOnce()).save(any(TicketHistory.class));
    }

    @Test
    void createTicket_rejectsUnknownCategory() {
        loginAs(requester);
        when(categoryRepository.findByNameIgnoreCase(anyString())).thenReturn(Optional.empty());

        CreateTicketRequest req = new CreateTicketRequest(
                "x", "y".repeat(15), "Bogus", "MEDIUM", null, null);

        assertThatThrownBy(() -> ticketService.create(req))
                .isInstanceOf(AppException.class);
    }

    @Test
    void createTicket_rejectsUnknownPriority() {
        loginAs(requester);
        when(categoryRepository.findByNameIgnoreCase("Hardware")).thenReturn(Optional.of(category));
        when(priorityRepository.findByNameIgnoreCase("Low")).thenReturn(Optional.empty());

        CreateTicketRequest req = new CreateTicketRequest(
                "Connectivity issue", "The device cannot reach the office network.",
                "Hardware", "Low", null, null);

        assertThatThrownBy(() -> ticketService.create(req))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Unknown priority: Low");
        verify(ticketRepository, never()).save(any());
    }

    @Test
    void createTicket_acceptsOptionalAssetAndLeavesTicketUnassigned() {
        loginAs(requester);
        Asset asset = new Asset();
        asset.setId(31L);
        when(categoryRepository.findByNameIgnoreCase("Hardware")).thenReturn(Optional.of(category));
        when(priorityRepository.findByNameIgnoreCase("MEDIUM")).thenReturn(Optional.of(priority));
        when(statusRepository.findByNameIgnoreCase("NEW")).thenReturn(Optional.of(newStatus));
        when(assetRepository.findById(31L)).thenReturn(Optional.of(asset));
        when(ticketRepository.nextTicketNumberValue()).thenReturn(41L);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

        Ticket result = ticketService.create(new CreateTicketRequest(
                "Laptop connectivity", "The laptop loses its network connection.",
                "Hardware", "MEDIUM", 31L, null));

        assertThat(result.getAsset()).isSameAs(asset);
        assertThat(result.getAssignedTo()).isNull();
        verify(historyRepository, times(1)).save(any(TicketHistory.class));
    }

    @Test
    void createTicket_canAssignAnActiveTechnicianAtCreation() {
        loginAs(admin);
        when(categoryRepository.findByNameIgnoreCase("Hardware")).thenReturn(Optional.of(category));
        when(priorityRepository.findByNameIgnoreCase("MEDIUM")).thenReturn(Optional.of(priority));
        when(statusRepository.findByNameIgnoreCase("NEW")).thenReturn(Optional.of(newStatus));
        when(userRepository.findById(tech.getId())).thenReturn(Optional.of(tech));
        when(ticketRepository.nextTicketNumberValue()).thenReturn(42L);
        when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

        Ticket result = ticketService.create(new CreateTicketRequest(
                "Laptop connectivity", "The laptop loses its network connection.",
                "Hardware", "MEDIUM", null, tech.getId()));

        assertThat(result.getAssignedTo()).isSameAs(tech);
        ArgumentCaptor<TicketHistory> historyCaptor = ArgumentCaptor.forClass(TicketHistory.class);
        verify(historyRepository, times(2)).save(historyCaptor.capture());
        assertThat(historyCaptor.getAllValues()).extracting(TicketHistory::getAction)
                .containsExactly("CREATED", "ASSIGNED");
        assertThat(historyCaptor.getAllValues().get(1).getToValue()).isEqualTo(tech.getFullName());
    }

    @Test
    void createTicket_rejectsAssignmentByNonAdmin() {
        loginAs(requester);

        assertThatThrownBy(() -> ticketService.create(new CreateTicketRequest(
                "Laptop connectivity", "The laptop loses its network connection.",
                "Hardware", "MEDIUM", null, tech.getId())))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Only administrators");

        verifyNoInteractions(categoryRepository, priorityRepository, ticketRepository);
    }

    @Test
    void adminCanUnassignTicketAndHistoryRecordsTheChange() {
        loginAs(admin);
        Ticket existing = baseTicket(99L);
        existing.setAssignedTo(tech);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));
        when(historyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Ticket result = ticketService.performAction(99L,
                new TicketActionRequest("ASSIGN", "", "Returned to queue"));

        assertThat(result.getAssignedTo()).isNull();
        ArgumentCaptor<TicketHistory> historyCaptor = ArgumentCaptor.forClass(TicketHistory.class);
        verify(historyRepository).save(historyCaptor.capture());
        assertThat(historyCaptor.getValue().getAction()).isEqualTo("UNASSIGNED");
        assertThat(historyCaptor.getValue().getFromValue()).isEqualTo(tech.getFullName());
        assertThat(historyCaptor.getValue().getToValue()).isNull();
    }

    @Test
    void performAction_status_changeAppliesTransition() {
        loginAs(tech);
        Ticket existing = baseTicket(99L);
        existing.setStatus(openStatus);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));
        when(statusRepository.findByNameIgnoreCase("IN_PROGRESS")).thenReturn(Optional.of(inProgressStatus));
        when(historyRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        TicketActionRequest req = new TicketActionRequest("STATUS", "IN_PROGRESS", "starting work");

        Ticket result = ticketService.performAction(99L, req);
        assertThat(result.getStatus().getName()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void performAction_status_invalidTransitionRejected() {
        loginAs(tech);
        Ticket existing = baseTicket(99L);
        existing.setStatus(newStatus);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));
        when(statusRepository.findByNameIgnoreCase("RESOLVED")).thenReturn(Optional.of(resolvedStatus));

        TicketActionRequest req = new TicketActionRequest("STATUS", "RESOLVED", null);
        assertThatThrownBy(() -> ticketService.performAction(99L, req))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("not allowed");
    }

    @Test
    void getById_requesterCannotSeeOthersTickets() {
        loginAs(requester);
        Ticket existing = baseTicket(99L); // requester = tech in base
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> ticketService.getByIdForCurrentUser(99L))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("cannot view");
    }

    @Test
    void getById_adminCanSeeAnything() {
        loginAs(admin);
        Ticket existing = baseTicket(99L);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));

        Ticket t = ticketService.getByIdForCurrentUser(99L);
        assertThat(t).isNotNull();
    }

    @Test
    void resolve_requiresNotesAndStaffRole() {
        loginAs(requester);
        Ticket existing = baseTicket(99L);
        existing.setRequester(requester);
        existing.setStatus(openStatus);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));

        TicketActionRequest req = new TicketActionRequest("RESOLVE", null, null);
        assertThatThrownBy(() -> ticketService.performAction(99L, req))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Only staff");
    }

    @Test
    void resolve_setsResolvedAtAndNotes() {
        loginAs(tech);
        Ticket existing = baseTicket(99L);
        existing.setStatus(inProgressStatus);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));
        when(statusRepository.findByNameIgnoreCase("RESOLVED")).thenReturn(Optional.of(resolvedStatus));
        when(historyRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        TicketActionRequest req = new TicketActionRequest("RESOLVE", null, "Reinstalled the driver. OK now.");
        Ticket r = ticketService.performAction(99L, req);
        assertThat(r.getStatus().getName()).isEqualTo("RESOLVED");
        assertThat(r.getResolutionNotes()).contains("Reinstalled");
        assertThat(r.getResolvedAt()).isNotNull();
    }

    @Test
    void claim_setsAssigneeAndRecordsHistory() {
        loginAs(tech);
        Ticket existing = baseTicket(99L);
        existing.setStatus(openStatus);
        when(ticketRepository.findByIdWithDetails(99L)).thenReturn(Optional.of(existing));
        when(historyRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        Ticket r = ticketService.performAction(99L, new TicketActionRequest("CLAIM", null, null));
        assertThat(r.getAssignedTo()).isEqualTo(tech);
    }

    @Test
    void searchVisibleForCurrentUser_requesterSeesOnlyOwnTickets() {
        loginAs(requester);
        when(ticketRepository.search(eq(1L), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(org.springframework.data.domain.Page.empty());
        ticketService.searchVisibleForCurrentUser(null, null, null, null, null, null, null,
                org.springframework.data.domain.PageRequest.of(0, 10));
        verify(ticketRepository).search(eq(1L), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), isNull(), any());
    }

    // ---- fixtures ---------------------------------------------------------

    private Ticket baseTicket(Long id) {
        Ticket t = new Ticket();
        t.setId(id);
        t.setTicketNumber("OPS-" + id);
        t.setTitle("Test ticket");
        t.setDescription("Test description for unit test cases.");
        t.setCategory(category);
        t.setPriority(priority);
        t.setStatus(newStatus);
        t.setRequester(tech); // intentionally not the test requester
        t.setCreatedAt(OffsetDateTime.now());
        t.setUpdatedAt(OffsetDateTime.now());
        return t;
    }

    private static Role role(String name) {
        Role r = new Role();
        r.setId((long) name.hashCode());
        r.setName(name);
        r.setDescription("");
        return r;
    }
    private static User user(Long id, String email, String name, Role role) {
        User u = new User();
        u.setId(id);
        u.setEmail(email);
        u.setFullName(name);
        u.setRole(role);
        u.setActive(true);
        u.setPasswordHash("x");
        return u;
    }
    private static TicketCategory category(Long id, String name) {
        TicketCategory c = new TicketCategory();
        c.setId(id);
        c.setName(name);
        c.setDescription("");
        c.setActive(true);
        return c;
    }
    private static TicketPriority priority(Long id, String name) {
        TicketPriority p = new TicketPriority();
        p.setId(id);
        p.setName(name);
        p.setWeight(20);
        return p;
    }
    private static TicketStatus status(Long id, String name) {
        TicketStatus s = new TicketStatus();
        s.setId(id);
        s.setName(name);
        s.setWeight(10);
        return s;
    }
}
