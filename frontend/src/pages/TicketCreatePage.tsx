import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useNavigate } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, apiGet, apiPost } from '../api/client';
import type { AssetSummary, CategorySummary, TicketDetail, UserSummary } from '../api/types';
import { useAuth } from '../auth/useAuth';
import { pushToast } from '../components/toastBus';

const createSchema = z.object({
  title: z.string().min(5, 'Title must be at least 5 characters').max(200),
  description: z.string().min(10, 'Please describe the problem in at least 10 characters').max(8000),
  category: z.string().min(1, 'Choose a category'),
  priority: z.enum(['LOW', 'MEDIUM', 'HIGH', 'URGENT']),
  assetId: z.number().int().nullable(),
  assignedToId: z.number().int().nullable()
});
type CreateForm = z.infer<typeof createSchema>;

export function TicketCreatePage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const categories = useQuery({
    queryKey: ['categories'],
    queryFn: () => apiGet<CategorySummary[]>('/api/categories'),
    staleTime: 5 * 60_000
  });

  const technicians = useQuery({
    queryKey: ['technicians'],
    queryFn: () => apiGet<UserSummary[]>('/api/users/technicians'),
    enabled: user?.role === 'ADMIN',
    staleTime: 5 * 60_000
  });

  const myAssets = useQuery({
    queryKey: ['assets-mine'],
    queryFn: () => user ? apiGet<AssetSummary[]>(`/api/assets/by-user/${user.id}`) : Promise.resolve([]),
    enabled: !!user
  });

  const { register, handleSubmit, formState: { errors }, watch } = useForm<CreateForm>({
    resolver: zodResolver(createSchema),
    defaultValues: {
      title: '',
      description: '',
      category: '',
      priority: 'MEDIUM',
      assetId: null,
      assignedToId: null
    }
  });

  const mutation = useMutation({
    mutationFn: (body: CreateForm) => apiPost<TicketDetail>('/api/tickets', {
      title: body.title,
      description: body.description,
      category: body.category,
      priority: body.priority,
      assetId: body.assetId,
      assignedToId: body.assignedToId
    }),
    onSuccess: (t) => {
      pushToast(`Ticket ${t.ticketNumber} created.`, 'success');
      qc.invalidateQueries({ queryKey: ['tickets'] });
      qc.invalidateQueries({ queryKey: ['dashboard'] });
      navigate(`/tickets/${t.id}`);
    },
    onError: (cause) => {
      const fieldErrors = cause instanceof ApiError
        ? Object.values(cause.problem?.errors ?? {}).flat().filter(Boolean).join(' ')
        : '';
      const detail = fieldErrors || (cause instanceof Error ? cause.message : 'Please try again.');
      pushToast(`Failed to create ticket: ${detail}`, 'error');
    }
  });

  const selectedAssetId = watch('assetId');

  return (
    <div className="stack" style={{ maxWidth: 720 }}>
      <h1>New ticket</h1>
      <p className="muted">Please describe the problem clearly so the technician can help you faster.</p>

      <form className="card form" onSubmit={handleSubmit(values => mutation.mutate(values))} noValidate>
        <div className="field">
          <label htmlFor="title">Title</label>
          <input id="title" placeholder="Short summary of the problem"
            aria-invalid={!!errors.title}
            {...register('title')} />
          {errors.title && <span className="field-error">{errors.title.message}</span>}
        </div>

        <div className="field">
          <label htmlFor="description">Description</label>
          <textarea id="description" rows={6} placeholder="What happened, when, and what you have already tried."
            aria-invalid={!!errors.description}
            {...register('description')} />
          {errors.description && <span className="field-error">{errors.description.message}</span>}
        </div>

        <div className="row" style={{ gap: 16, flexWrap: 'wrap' }}>
          <div className="field" style={{ flex: 1, minWidth: 220 }}>
            <label htmlFor="category">Category</label>
            <select id="category" aria-invalid={!!errors.category}
              {...register('category')}>
              <option value="">Select…</option>
              {(categories.data ?? []).map(c => (
                <option key={c.id} value={c.name}>{c.name}</option>
              ))}
            </select>
            {errors.category && <span className="field-error">{errors.category.message}</span>}
          </div>

          <div className="field" style={{ flex: 1, minWidth: 220 }}>
            <label htmlFor="priority">Priority</label>
            <select id="priority" {...register('priority')}>
              <option value="LOW">Low</option>
              <option value="MEDIUM">Medium</option>
              <option value="HIGH">High</option>
              <option value="URGENT">Urgent</option>
            </select>
          </div>
        </div>

        <div className="field">
          <label htmlFor="assetId">Related asset (optional)</label>
          <select id="assetId" {...register('assetId', {
            setValueAs: (v) => v === '' || v == null ? null : Number(v)
          })}>
            <option value="">None</option>
            {(myAssets.data ?? []).map(a => (
              <option key={a.id} value={a.id}>{a.assetTag} — {a.name}</option>
            ))}
          </select>
          {selectedAssetId == null && (
            <span className="hint">Select an asset if the request relates to specific equipment assigned to you.</span>
          )}
        </div>

        {user?.role === 'ADMIN' && (
          <div className="field">
            <label htmlFor="assignedToId">Assign to (optional)</label>
            <select id="assignedToId" {...register('assignedToId', {
              setValueAs: (v) => v === '' || v == null ? null : Number(v)
            })}>
              <option value="">Leave unassigned</option>
              {(technicians.data ?? []).map(t => (
                <option key={t.id} value={t.id}>{t.fullName}</option>
              ))}
            </select>
          </div>
        )}

        <div className="row end" style={{ marginTop: 8 }}>
          <button type="button" className="btn" onClick={() => navigate(-1)}>Cancel</button>
          <button type="submit" className="btn btn-primary" disabled={mutation.isPending}>
            {mutation.isPending ? 'Submitting…' : 'Submit ticket'}
          </button>
        </div>
      </form>
    </div>
  );
}
