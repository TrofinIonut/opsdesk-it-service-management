import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiGet, apiPost } from '../api/client';
import type { CommentView, HistoryEntry, TicketDetail } from '../api/types';
import { TicketDetailPage } from './TicketDetailPage';

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: {
    id: 6, email: 'requester@example.test', fullName: 'Jordan Lee', role: 'REQUESTER', active: true,
    createdAt: null, updatedAt: null
  } })
}));
vi.mock('../api/client', () => ({ apiGet: vi.fn(), apiPost: vi.fn(), apiPut: vi.fn() }));
vi.mock('../components/toastBus', () => ({ pushToast: vi.fn() }));

const ticket: TicketDetail = {
  id: 44, ticketNumber: 'OPS-000044', title: 'Laptop cannot connect',
  description: 'The laptop cannot connect to office Wi-Fi.', status: 'NEW', priority: 'HIGH',
  category: 'Hardware', requesterId: 6, requesterName: 'Jordan Lee',
  assignedToId: null, assignedToName: null, assetId: null, assetTag: null, assetName: null,
  resolutionNotes: null, createdAt: '2026-12-05T10:00:00Z', updatedAt: '2026-12-05T10:00:00Z',
  resolvedAt: null, closedAt: null
};

function renderTicketDetail() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <QueryClientProvider client={queryClient}>
      <MemoryRouter initialEntries={['/tickets/44']}>
        <Routes><Route path="/tickets/:id" element={<TicketDetailPage />} /></Routes>
      </MemoryRouter>
    </QueryClientProvider>
  );
}

describe('TicketDetailPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(apiGet).mockImplementation(async path => {
      if (path === '/api/tickets/44') return ticket as never;
      if (path === '/api/tickets/44/comments') return [] as CommentView[] as never;
      if (path === '/api/tickets/44/history') return [] as HistoryEntry[] as never;
      return [] as never;
    });
  });

  it('shows ticket details and requester-safe actions', async () => {
    renderTicketDetail();

    expect(await screen.findByRole('heading', { name: 'Laptop cannot connect' })).toBeInTheDocument();
    expect(screen.getByText('OPS-000044')).toBeInTheDocument();
    expect(screen.getByText('No comments yet.')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Resolve' })).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Internal note (hidden from requester)')).not.toBeInTheDocument();
  });

  it('posts a requester comment as public conversation text', async () => {
    const user = userEvent.setup();
    vi.mocked(apiPost).mockResolvedValue(undefined as never);
    renderTicketDetail();

    await screen.findByRole('heading', { name: 'Laptop cannot connect' });
    await user.type(screen.getByLabelText('Add a comment'), 'I restarted the laptop.');
    fireEvent.click(screen.getByRole('button', { name: 'Post comment' }));

    await waitFor(() => expect(apiPost).toHaveBeenCalledWith('/api/tickets/44/comments', {
      body: 'I restarted the laptop.', internal: false
    }));
  });
});
