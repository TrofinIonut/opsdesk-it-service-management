import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiGet } from '../api/client';
import type { CategorySummary, PageResponse, TicketSummary } from '../api/types';
import { TicketListPage } from './TicketListPage';

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: {
    id: 6, email: 'requester@example.test', fullName: 'Jordan Lee', role: 'REQUESTER', active: true,
    createdAt: null, updatedAt: null
  } })
}));
vi.mock('../api/client', () => ({ apiGet: vi.fn() }));

const ticket: TicketSummary = {
  id: 44, ticketNumber: 'OPS-000044', title: 'Laptop cannot connect', status: 'OPEN',
  priority: 'HIGH', category: 'Hardware', requesterId: 6, requesterName: 'Jordan Lee',
  assignedToId: null, assignedToName: null, assetId: null,
  createdAt: '2026-12-05T10:00:00Z', updatedAt: '2026-12-05T10:30:00Z'
};
const page: PageResponse<TicketSummary> = {
  content: [ticket], page: 0, size: 20, totalElements: 1, totalPages: 1
};
const categories: CategorySummary[] = [
  { id: 1, name: 'Hardware', description: 'Equipment', active: true }
];

function renderTicketList() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter><TicketListPage /></MemoryRouter>
    </QueryClientProvider>
  );
}

describe('TicketListPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/tickets' ? page : categories) as never);
  });

  it('renders the requester ticket queue from the API', async () => {
    renderTicketList();

    expect(await screen.findByText('OPS-000044')).toBeInTheDocument();
    expect(screen.getByText('Laptop cannot connect')).toBeInTheDocument();
    expect(screen.getByText('Tickets you raised.')).toBeInTheDocument();
  });

  it('applies the search term to the server query', async () => {
    const user = userEvent.setup();
    renderTicketList();

    await screen.findByText('OPS-000044');
    await user.type(screen.getByLabelText('Search'), 'OPS-000044');
    fireEvent.click(screen.getByRole('button', { name: 'Apply' }));

    await waitFor(() => expect(apiGet).toHaveBeenLastCalledWith('/api/tickets', expect.objectContaining({
      q: 'OPS-000044', page: 0, size: 20
    })));
  });
});
