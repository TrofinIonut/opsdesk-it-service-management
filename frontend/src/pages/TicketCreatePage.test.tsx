import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, apiGet, apiPost } from '../api/client';
import { pushToast } from '../components/toastBus';
import type { CategorySummary, TicketDetail } from '../api/types';
import { TicketCreatePage } from './TicketCreatePage';

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: {
    id: 6, email: 'requester@example.test', fullName: 'Jordan Lee', role: 'REQUESTER', active: true,
    createdAt: null, updatedAt: null
  } })
}));
vi.mock('../api/client', async importOriginal => {
  const actual = await importOriginal<typeof import('../api/client')>();
  return { ...actual, apiGet: vi.fn(), apiPost: vi.fn() };
});
vi.mock('../components/toastBus', () => ({ pushToast: vi.fn() }));

const categories: CategorySummary[] = [
  { id: 1, name: 'Hardware', description: 'Equipment', active: true }
];

function renderTicketCreate() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/tickets/new']}>
        <Routes>
          <Route path="/tickets/new" element={<TicketCreatePage />} />
          <Route path="/tickets/:id" element={<h1>Ticket detail opened</h1>} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('TicketCreatePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/categories' ? categories : []) as never);
  });

  it('shows required field validation without sending an incomplete ticket', async () => {
    renderTicketCreate();
    fireEvent.click(screen.getByRole('button', { name: 'Submit ticket' }));

    expect(await screen.findByText('Title must be at least 5 characters')).toBeInTheDocument();
    expect(screen.getByText('Please describe the problem in at least 10 characters')).toBeInTheDocument();
    expect(screen.getByText('Choose a category')).toBeInTheDocument();
    expect(apiPost).not.toHaveBeenCalled();
  });

  it('creates a ticket and opens the returned ticket', async () => {
    vi.mocked(apiPost).mockResolvedValue({
      id: 44, ticketNumber: 'OPS-000044'
    } as TicketDetail);
    const user = userEvent.setup();
    renderTicketCreate();

    await user.type(screen.getByLabelText('Title'), 'Laptop cannot connect');
    await user.type(screen.getByLabelText('Description'), 'The laptop cannot connect to office Wi-Fi.');
    await user.selectOptions(await screen.findByLabelText('Category'), 'Hardware');
    await user.selectOptions(screen.getByLabelText('Priority'), 'HIGH');
    await user.click(screen.getByRole('button', { name: 'Submit ticket' }));

    await waitFor(() => expect(apiPost).toHaveBeenCalledWith('/api/tickets', {
      title: 'Laptop cannot connect',
      description: 'The laptop cannot connect to office Wi-Fi.',
      category: 'Hardware',
      priority: 'HIGH',
      assetId: null,
      assignedToId: null
    }));
    expect(await screen.findByRole('heading', { name: 'Ticket detail opened' })).toBeInTheDocument();
  });

  it('shows the server validation detail when ticket creation fails', async () => {
    vi.mocked(apiPost).mockRejectedValue(new ApiError(
      'Category "Hardware" is inactive.',
      400,
      { title: 'Bad Request', status: 400, detail: 'Category "Hardware" is inactive.' }
    ));
    const user = userEvent.setup();
    renderTicketCreate();

    await user.type(screen.getByLabelText('Title'), 'Laptop cannot connect');
    await user.type(screen.getByLabelText('Description'), 'The laptop cannot connect to office Wi-Fi.');
    await user.selectOptions(await screen.findByLabelText('Category'), 'Hardware');
    await user.click(screen.getByRole('button', { name: 'Submit ticket' }));

    await waitFor(() => expect(pushToast).toHaveBeenCalledWith(
      'Failed to create ticket: Category "Hardware" is inactive.', 'error'
    ));
  });
});
