import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiPost, apiPut } from '../api/client';
import { ProfilePage } from './ProfilePage';

const refreshMock = vi.hoisted(() => vi.fn().mockResolvedValue(undefined));
vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: {
    id: 6, email: 'jordan@example.test', fullName: 'Jordan Lee', role: 'REQUESTER', active: true,
    createdAt: null, updatedAt: null
  }, refresh: refreshMock })
}));
vi.mock('../api/client', () => ({ apiPost: vi.fn(), apiPut: vi.fn() }));

function renderProfile() {
  const queryClient = new QueryClient();
  return render(<QueryClientProvider client={queryClient}><ProfilePage /></QueryClientProvider>);
}

describe('ProfilePage', () => {
  beforeEach(() => { vi.clearAllMocks(); refreshMock.mockResolvedValue(undefined); });

  it('shows current account details and rejects nonmatching password confirmation locally', async () => {
    renderProfile();
    expect(screen.getByLabelText('Email')).toHaveValue('jordan@example.test');
    fireEvent.change(screen.getByLabelText('Current password'), { target: { value: 'old-pass1' } });
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'next-pass2' } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'different3' } });
    fireEvent.click(screen.getByRole('button', { name: 'Change password' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('The new passwords do not match.');
    expect(apiPost).not.toHaveBeenCalled();
  });

  it('submits the current and new password to the authenticated endpoint', async () => {
    vi.mocked(apiPost).mockResolvedValue(undefined as never);
    renderProfile();
    fireEvent.change(screen.getByLabelText('Current password'), { target: { value: 'old-pass1' } });
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'next-pass2' } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'next-pass2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Change password' }));

    await waitFor(() => expect(apiPost).toHaveBeenCalledWith('/api/users/me/password', {
      currentPassword: 'old-pass1', newPassword: 'next-pass2'
    }));
  });

  it('updates the signed-in user profile and refreshes the session view', async () => {
    vi.mocked(apiPut).mockResolvedValue({} as never);
    renderProfile();
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: '  Jordan Morgan  ' } });
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: '  jordan.morgan@example.test  ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save profile' }));

    await waitFor(() => expect(apiPut).toHaveBeenCalledWith('/api/auth/profile', {
      fullName: 'Jordan Morgan', email: 'jordan.morgan@example.test'
    }));
    await waitFor(() => expect(refreshMock).toHaveBeenCalled());
  });

  it('shows profile update errors returned by the API', async () => {
    vi.mocked(apiPut).mockRejectedValue(new Error('Email already in use.'));
    renderProfile();
    fireEvent.click(screen.getByRole('button', { name: 'Save profile' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Email already in use.');
  });
});
