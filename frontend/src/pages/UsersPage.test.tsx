import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiGet, apiPost } from '../api/client';
import type { PageResponse, UserSummary } from '../api/types';
import { UsersPage } from './UsersPage';

vi.mock('../api/client', () => ({ apiGet: vi.fn(), apiPost: vi.fn(), apiPut: vi.fn() }));

const person: UserSummary = {
  id: 17, email: 'jordan@example.test', fullName: 'Jordan Lee', role: 'TECHNICIAN', active: true
};
const users: PageResponse<UserSummary> = { content: [person], page: 0, size: 20, totalElements: 1, totalPages: 1 };

function renderUsers() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={queryClient}><UsersPage /></QueryClientProvider>);
}

describe('UsersPage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('renders account role and status from the API', async () => {
    vi.mocked(apiGet).mockResolvedValue(users as never);
    renderUsers();
    expect(await screen.findByText('Jordan Lee')).toBeInTheDocument();
    const accountRow = screen.getByText(person.fullName).closest('tr')!;
    expect(within(accountRow).getByText('TECHNICIAN')).toBeInTheDocument();
    expect(within(accountRow).getByText('Active')).toBeInTheDocument();
    expect(screen.getByText('1 users')).toBeInTheDocument();
  });

  it('creates an account only after required fields are filled and submits the selected role', async () => {
    vi.mocked(apiGet).mockResolvedValue(users as never);
    vi.mocked(apiPost).mockResolvedValue({} as never);
    renderUsers();
    fireEvent.click(await screen.findByRole('button', { name: 'Add user' }));

    const dialog = screen.getByRole('dialog', { name: 'Create user' });
    const create = within(dialog).getByRole('button', { name: 'Create user' });
    expect(create).toBeDisabled();
    fireEvent.change(within(dialog).getByLabelText('Full name'), { target: { value: 'Rae Requester' } });
    fireEvent.change(within(dialog).getByLabelText('Email'), { target: { value: 'rae@example.test' } });
    fireEvent.change(within(dialog).getByLabelText('Role'), { target: { value: 'REQUESTER' } });
    fireEvent.change(within(dialog).getByLabelText('Initial password'), { target: { value: 'TestPass1234' } });
    expect(create).toBeEnabled();
    fireEvent.click(create);

    await waitFor(() => expect(vi.mocked(apiPost).mock.calls.length).toBeGreaterThan(0));
    const [path, payload] = vi.mocked(apiPost).mock.calls.at(-1)!;
    expect(path).toBe('/api/users');
    expect(payload).toMatchObject({ email: 'rae@example.test', fullName: 'Rae Requester', role: 'REQUESTER' });
    expect((payload as { password: string }).password).toBeTruthy();
  });
});
