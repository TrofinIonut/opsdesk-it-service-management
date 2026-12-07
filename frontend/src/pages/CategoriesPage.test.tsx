import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiGet, apiPut } from '../api/client';
import type { CategorySummary } from '../api/types';
import { CategoriesPage } from './CategoriesPage';

vi.mock('../api/client', () => ({ apiGet: vi.fn(), apiPost: vi.fn(), apiPut: vi.fn() }));

const category: CategorySummary = { id: 5, name: 'Email', description: 'Mail and calendar', active: true };

function renderCategories() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(<QueryClientProvider client={queryClient}><CategoriesPage /></QueryClientProvider>);
}

describe('CategoriesPage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('shows category status and sends the inverse active state when deactivated', async () => {
    vi.mocked(apiGet).mockResolvedValue([category] as never);
    vi.mocked(apiPut).mockResolvedValue({} as never);
    renderCategories();

    expect(await screen.findByText('Mail and calendar')).toBeInTheDocument();
    expect(screen.getByText('Active')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Deactivate' }));

    await waitFor(() => expect(apiPut).toHaveBeenCalledWith('/api/categories/5', {
      name: 'Email', description: 'Mail and calendar', active: false
    }));
  });

  it('opens the edit form with the selected category details', async () => {
    vi.mocked(apiGet).mockResolvedValue([category] as never);
    renderCategories();
    await screen.findByText('Email');
    fireEvent.click(screen.getByRole('button', { name: 'Edit' }));
    expect(screen.getByRole('dialog', { name: 'Edit Email' })).toBeInTheDocument();
    expect(screen.getByDisplayValue('Mail and calendar')).toBeInTheDocument();
  });
});
