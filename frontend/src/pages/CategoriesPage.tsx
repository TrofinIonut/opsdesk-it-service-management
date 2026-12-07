import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { apiGet, apiPost, apiPut } from '../api/client';
import type { CategorySummary } from '../api/types';
import { Modal } from '../components/Modal';
import { pushToast } from '../components/toastBus';

export function CategoriesPage() {
  const qc = useQueryClient();
  const [editing, setEditing] = useState<CategorySummary | null>(null);
  const [creating, setCreating] = useState(false);

  const query = useQuery({
    queryKey: ['categories-all'],
    queryFn: () => apiGet<CategorySummary[]>('/api/categories/all')
  });

  const toggleMutation = useMutation({
    mutationFn: (c: CategorySummary) =>
      apiPut(`/api/categories/${c.id}`, {
        name: c.name,
        description: c.description,
        active: !c.active
      }),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['categories-all'] });
      qc.invalidateQueries({ queryKey: ['categories'] });
      pushToast('Category updated.', 'success');
    }
  });

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Categories</h1>
          <p className="muted">Used to triage incoming tickets.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setCreating(true)}>Add category</button>
      </div>

      {query.isLoading && <p><span className="spinner" /> Loading categories…</p>}
      {query.data && (
        <div className="card" style={{ padding: 0 }}>
          <table className="table">
            <thead><tr><th>Name</th><th>Description</th><th>Status</th><th /></tr></thead>
            <tbody>
              {query.data.length === 0 && (
                <tr><td colSpan={4}><div className="empty">No categories yet.</div></td></tr>
              )}
              {query.data.map(c => (
                <tr key={c.id}>
                  <td><strong>{c.name}</strong></td>
                  <td>{c.description}</td>
                  <td>
                    {c.active
                      ? <span className="badge" style={{ background: 'var(--color-success-soft)', color: 'var(--color-success)' }}>Active</span>
                      : <span className="badge" style={{ background: 'var(--color-danger-soft)', color: 'var(--color-danger)' }}>Inactive</span>}
                  </td>
                  <td className="actions">
                    <button className="btn btn-sm" onClick={() => setEditing(c)}>Edit</button>{' '}
                    <button className="btn btn-sm" onClick={() => toggleMutation.mutate(c)}>
                      {c.active ? 'Deactivate' : 'Activate'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {creating && (
        <CategoryModal
          open
          title="Add category"
          onClose={() => setCreating(false)}
          onSaved={() => { setCreating(false); qc.invalidateQueries({ queryKey: ['categories-all'] }); qc.invalidateQueries({ queryKey: ['categories'] }); }}
        />
      )}
      {editing && (
        <CategoryModal
          open
          title={`Edit ${editing.name}`}
          initial={editing}
          onClose={() => setEditing(null)}
          onSaved={() => { setEditing(null); qc.invalidateQueries({ queryKey: ['categories-all'] }); qc.invalidateQueries({ queryKey: ['categories'] }); }}
        />
      )}
    </div>
  );
}

function CategoryModal({ open, title, initial, onClose, onSaved }:
  { open: boolean; title: string; initial?: CategorySummary; onClose: () => void; onSaved: () => void; }) {
  const [name, setName] = useState(initial?.name ?? '');
  const [description, setDescription] = useState(initial?.description ?? '');
  const [active, setActive] = useState(initial?.active ?? true);
  const [err, setErr] = useState<string | null>(null);

  const mutation = useMutation({
    mutationFn: () => initial
      ? apiPut(`/api/categories/${initial.id}`, { name, description, active })
      : apiPost('/api/categories', { name, description, active }),
    onSuccess: () => { pushToast('Saved.', 'success'); onSaved(); },
    onError: (e) => setErr((e as Error).message)
  });

  return (
    <Modal
      open={open}
      title={title}
      onClose={onClose}
      footer={
        <>
          <button className="btn" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={!name || mutation.isPending}
            onClick={() => { setErr(null); mutation.mutate(); }}>
            {mutation.isPending ? 'Saving…' : 'Save'}
          </button>
        </>
      }
    >
      {err && <div className="form-error">{err}</div>}
      <div className="form">
        <div className="field"><label htmlFor="category-name">Name</label>
          <input id="category-name" value={name} onChange={e => setName(e.target.value)} /></div>
        <div className="field"><label htmlFor="category-description">Description</label>
          <input id="category-description" value={description} onChange={e => setDescription(e.target.value)} /></div>
        <div className="field"><label className="checkbox-row">
          <input type="checkbox" checked={active} onChange={e => setActive(e.target.checked)} />
          Active
        </label></div>
      </div>
    </Modal>
  );
}
