package com.opsdesk.service;

import com.opsdesk.domain.Role;
import com.opsdesk.domain.User;
import com.opsdesk.dto.DashboardSummary;
import com.opsdesk.repository.TicketRepository;
import com.opsdesk.security.OpsUserDetailsService;
import com.opsdesk.security.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DashboardServiceTest {

    @Mock TicketRepository ticketRepository;
    private DashboardService dashboardService;

    @BeforeEach
    void setUp() {
        dashboardService = new DashboardService(ticketRepository);
        Role role = new Role();
        role.setName("REQUESTER");
        User user = new User();
        user.setId(101L);
        user.setRole(role);
        var details = new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(user));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(details, "test", details.getAuthorities()));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requesterDashboardUsesOnlyRequesterScopedAggregates() {
        when(ticketRepository.countOpenForRequester(101L)).thenReturn(2L);
        when(ticketRepository.countResolvedOrClosedForRequester(101L)).thenReturn(1L);
        when(ticketRepository.countByPriorityForRequester(101L))
                .thenReturn(List.<Object[]>of(new Object[]{"HIGH", 2L}));
        when(ticketRepository.countByCategoryForRequester(101L))
                .thenReturn(List.<Object[]>of(new Object[]{"Hardware", 3L}));
        when(ticketRepository.avgResolutionSecondsByRequesterSince(org.mockito.ArgumentMatchers.eq(101L),
                org.mockito.ArgumentMatchers.any())).thenReturn(3600.0);

        DashboardSummary result = dashboardService.build();

        assertThat(result.openTickets()).isEqualTo(2L);
        assertThat(result.resolvedOrClosedTickets()).isEqualTo(1L);
        assertThat(result.unassignedOpenTickets()).isZero();
        assertThat(result.byPriority()).containsExactly(new DashboardSummary.NameCount("HIGH", 2L));
        assertThat(result.byCategory()).containsExactly(new DashboardSummary.NameCount("Hardware", 3L));
        assertThat(result.technicianWorkload()).isEmpty();
        assertThat(result.avgResolutionHoursLast30d()).isEqualTo(1.0);
        assertThat(result.myQueue()).isEmpty();

        verify(ticketRepository).countOpenForRequester(101L);
        verify(ticketRepository).countResolvedOrClosedForRequester(101L);
        verify(ticketRepository).countByPriorityForRequester(101L);
        verify(ticketRepository).countByCategoryForRequester(101L);
        verify(ticketRepository).avgResolutionSecondsByRequesterSince(
                org.mockito.ArgumentMatchers.eq(101L), org.mockito.ArgumentMatchers.any());
        verifyNoMoreInteractions(ticketRepository);
    }

    @Test
    void avgResolutionNegativeAggregateReturnsNull() {
        when(ticketRepository.countOpenForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countResolvedOrClosedForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countByPriorityForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.countByCategoryForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.avgResolutionSecondsByRequesterSince(org.mockito.ArgumentMatchers.eq(101L),
                org.mockito.ArgumentMatchers.any())).thenReturn(-597600.0); // -166 hours

        DashboardSummary result = dashboardService.build();

        assertThat(result.avgResolutionHoursLast30d()).isNull();
        verify(ticketRepository).avgResolutionSecondsByRequesterSince(
                org.mockito.ArgumentMatchers.eq(101L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void avgResolutionZeroAggregateReturnsZeroHours() {
        when(ticketRepository.countOpenForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countResolvedOrClosedForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countByPriorityForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.countByCategoryForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.avgResolutionSecondsByRequesterSince(org.mockito.ArgumentMatchers.eq(101L),
                org.mockito.ArgumentMatchers.any())).thenReturn(0.0);

        DashboardSummary result = dashboardService.build();

        assertThat(result.avgResolutionHoursLast30d()).isEqualTo(0.0);
        verify(ticketRepository).avgResolutionSecondsByRequesterSince(
                org.mockito.ArgumentMatchers.eq(101L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void avgResolutionPositiveAggregateConvertsToHours() {
        when(ticketRepository.countOpenForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countResolvedOrClosedForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countByPriorityForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.countByCategoryForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.avgResolutionSecondsByRequesterSince(org.mockito.ArgumentMatchers.eq(101L),
                org.mockito.ArgumentMatchers.any())).thenReturn(7200.0); // 2 hours

        DashboardSummary result = dashboardService.build();

        assertThat(result.avgResolutionHoursLast30d()).isEqualTo(2.0);
        verify(ticketRepository).avgResolutionSecondsByRequesterSince(
                org.mockito.ArgumentMatchers.eq(101L), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void avgResolutionEmptyAggregateReturnsNull() {
        when(ticketRepository.countOpenForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countResolvedOrClosedForRequester(101L)).thenReturn(0L);
        when(ticketRepository.countByPriorityForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.countByCategoryForRequester(101L)).thenReturn(List.of());
        when(ticketRepository.avgResolutionSecondsByRequesterSince(org.mockito.ArgumentMatchers.eq(101L),
                org.mockito.ArgumentMatchers.any())).thenReturn(null);

        DashboardSummary result = dashboardService.build();

        assertThat(result.avgResolutionHoursLast30d()).isNull();
        verify(ticketRepository).avgResolutionSecondsByRequesterSince(
                org.mockito.ArgumentMatchers.eq(101L), org.mockito.ArgumentMatchers.any());
    }
}
