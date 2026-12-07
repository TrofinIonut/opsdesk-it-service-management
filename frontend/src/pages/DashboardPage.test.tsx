import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiGet } from '../api/client';
import type { DashboardSummary } from '../api/types';
import { DashboardPage } from './DashboardPage';

vi.mock('../api/client', () => ({ apiGet: vi.fn() }));
vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: { id: 8, email: 'admin@example.test', fullName: 'Ada Admin', role: 'ADMIN', active: true } })
}));

const dashboard: DashboardSummary = {
  openTickets: 6,
  resolvedOrClosedTickets: 4,
  unassignedOpenTickets: 2,
  byPriority: [{ name: 'HIGH', value: 3 }],
  byCategory: [{ name: 'Email', value: 4 }],
  technicianWorkload: [{ technicianId: 3, fullName: 'Theo Tech', openCount: 2 }],
  avgResolutionHoursLast30d: 2.5,
  myQueue: { myOpen: 1, unassignedOpen: 2 }
};

function renderDashboard() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={queryClient}><MemoryRouter><DashboardPage /></MemoryRouter></QueryClientProvider>);
}

describe('DashboardPage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('shows API-backed operations totals, technician workload, and queue links', async () => {
    vi.mocked(apiGet).mockResolvedValue(dashboard as never);
    renderDashboard();

    expect(await screen.findByText('6')).toBeInTheDocument();
    expect(screen.getByText('Unassigned open')).toBeInTheDocument();
    expect(screen.getByText('Theo Tech')).toBeInTheDocument();
    expect(screen.getByText('2.5 h')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Open tickets' })).toHaveAttribute('href', '/tickets');
    expect(apiGet).toHaveBeenCalledWith('/api/dashboard');
  });

  it('shows zero average resolution correctly', async () => {
    vi.mocked(apiGet).mockResolvedValue({ ...dashboard, avgResolutionHoursLast30d: 0 } as never);
    renderDashboard();

    expect(await screen.findByText('0.0 h')).toBeInTheDocument();
  });

  it('shows em dash for negative average resolution', async () => {
    vi.mocked(apiGet).mockResolvedValue({ ...dashboard, avgResolutionHoursLast30d: -166 } as never);
    renderDashboard();

    expect(await screen.findByText('—')).toBeInTheDocument();
  });

  it('shows em dash for null average resolution', async () => {
    vi.mocked(apiGet).mockResolvedValue({ ...dashboard, avgResolutionHoursLast30d: null } as never);
    renderDashboard();

    expect(await screen.findByText('—')).toBeInTheDocument();
  });

  it('shows a user-facing error when dashboard data cannot be loaded', async () => {
    vi.mocked(apiGet).mockRejectedValue(new Error('Server unavailable'));
    renderDashboard();
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not load dashboard.');
  });
});
