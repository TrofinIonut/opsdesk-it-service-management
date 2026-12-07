import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiDelete, apiGet, apiPost } from '../api/client';
import type { AssetSummary, PageResponse } from '../api/types';
import { AssetsPage } from './AssetsPage';

vi.mock('../api/client', () => ({
  apiDelete: vi.fn(),
  apiGet: vi.fn(),
  apiPost: vi.fn(),
  apiPut: vi.fn()
}));

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({ user: { role: 'ADMIN' } })
}));

const asset: AssetSummary = {
  id: 13, name: 'Finance laptop', assetTag: 'LAP-013', assetType: 'LAPTOP',
  manufacturer: 'Lenovo', model: 'ThinkPad', status: 'IN_USE',
  assignedUserId: 7, assignedUserName: 'Jordan Lee'
};

const result = (content: AssetSummary[]): PageResponse<AssetSummary> => ({
  content, page: 0, size: 10, totalElements: content.length, totalPages: 1
});

function renderAssets() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={queryClient}><AssetsPage /></QueryClientProvider>);
}

describe('AssetsPage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('renders live asset records', async () => {
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/assets' ? result([asset]) : []) as never);
    renderAssets();
    expect(await screen.findByText('Finance laptop')).toBeInTheDocument();
    expect(screen.getByText('LAP-013')).toBeInTheDocument();
    expect(screen.getByText('Jordan Lee')).toBeInTheDocument();
  });

  it('shows a real empty state when the API returns no assets', async () => {
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/assets' ? result([]) : []) as never);
    renderAssets();
    expect(await screen.findByText('No assets match these filters.')).toBeInTheDocument();
  });

  it('creates an asset through the existing API', async () => {
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/assets' ? result([]) : []) as never);
    vi.mocked(apiPost).mockResolvedValue({} as never);
    renderAssets();

    fireEvent.click(await screen.findByRole('button', { name: 'Add asset' }));
    fireEvent.change(await screen.findByLabelText('Name'), { target: { value: 'Shared monitor' } });
    fireEvent.change(screen.getByLabelText('Asset tag'), { target: { value: 'MON-100' } });
    fireEvent.change(screen.getByLabelText('Type'), { target: { value: 'MONITOR' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save asset' }));

    await waitFor(() => expect(apiPost).toHaveBeenCalledWith('/api/assets', expect.objectContaining({
      name: 'Shared monitor', assetTag: 'MON-100', assetType: 'MONITOR', status: 'IN_USE'
    })));
  });

  it('asks before deleting an asset and calls the guarded delete endpoint', async () => {
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/assets' ? result([asset]) : []) as never);
    vi.mocked(apiDelete).mockResolvedValue(undefined as never);
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(true);
    renderAssets();

    fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));

    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('Delete Finance laptop (LAP-013)?'));
    await waitFor(() => expect(apiDelete).toHaveBeenCalledWith('/api/assets/13'));
  });

  it('does not delete an asset when confirmation is cancelled', async () => {
    vi.mocked(apiGet).mockImplementation(async path =>
      (path === '/api/assets' ? result([asset]) : []) as never);
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    renderAssets();

    fireEvent.click(await screen.findByRole('button', { name: 'Delete' }));

    expect(confirm).toHaveBeenCalled();
    expect(apiDelete).not.toHaveBeenCalled();
  });
});
