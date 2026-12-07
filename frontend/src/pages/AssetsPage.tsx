import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiDelete, apiGet, apiPost, apiPut } from '../api/client';
import { useAuth } from '../auth/useAuth';
import type { AssetDetail, AssetSummary, PageResponse, UserSummary } from '../api/types';
import { Modal } from '../components/Modal';
import { Pagination } from '../components/Pagination';
import { pushToast } from '../components/toastBus';

const PAGE_SIZE = 10;
const ASSET_STATUSES = ['IN_USE', 'IN_STOCK', 'REPAIR', 'RETIRED'];

export function AssetsPage() {
  const { user } = useAuth();
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('');
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<AssetSummary | null>(null);
  const [creating, setCreating] = useState(false);

  const assets = useQuery({
    queryKey: ['assets', search, status, page],
    queryFn: () => apiGet<PageResponse<AssetSummary>>('/api/assets', {
      q: search || undefined, status: status || undefined, page, size: PAGE_SIZE
    })
  });

  const deleteAsset = useMutation({
    mutationFn: (id: number) => apiDelete(`/api/assets/${id}`),
    onSuccess: () => {
      pushToast('Asset deleted.', 'success');
      refresh();
    },
    onError: cause => pushToast((cause as Error).message, 'error')
  });

  function refresh() {
    void queryClient.invalidateQueries({ queryKey: ['assets'] });
  }

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Assets</h1>
          <p className="muted">Inventory records returned by OpsDesk.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setCreating(true)}>Add asset</button>
      </div>

      <section className="card stack" aria-label="Asset filters">
        <div className="filters">
          <div className="field">
            <label htmlFor="asset-search">Search</label>
            <input id="asset-search" value={search} placeholder="Name, tag, maker or model"
              onChange={event => { setSearch(event.target.value); setPage(0); }} />
          </div>
          <div className="field">
            <label htmlFor="asset-status">Status</label>
            <select id="asset-status" value={status}
              onChange={event => { setStatus(event.target.value); setPage(0); }}>
              <option value="">All statuses</option>
              {ASSET_STATUSES.map(item => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
            </select>
          </div>
        </div>
      </section>

      {assets.isLoading && <p role="status"><span className="spinner" /> Loading assets…</p>}
      {assets.isError && <div className="form-error" role="alert">Could not load assets: {(assets.error as Error).message}</div>}
      {assets.data && (
        <section className="card" style={{ padding: 0 }} aria-label="Asset inventory">
          <table className="table">
            <thead><tr><th>Asset</th><th>Type</th><th>Status</th><th>Assigned to</th><th /></tr></thead>
            <tbody>
              {assets.data.content.length === 0 && (
                <tr><td colSpan={5}><div className="empty">No assets match these filters.</div></td></tr>
              )}
              {assets.data.content.map(asset => (
                <tr key={asset.id}>
                  <td><strong>{asset.name}</strong><br /><code>{asset.assetTag}</code></td>
                  <td>{asset.assetType}</td>
                  <td>{asset.status.replace('_', ' ')}</td>
                  <td>{asset.assignedUserName ?? 'Unassigned'}</td>
                  <td className="actions">
                    <button className="btn btn-sm" onClick={() => setEditing(asset)}>Edit</button>
                    {user?.role === 'ADMIN' && <button className="btn btn-sm btn-danger"
                      disabled={deleteAsset.isPending && deleteAsset.variables === asset.id}
                      onClick={() => {
                        if (window.confirm(`Delete ${asset.name} (${asset.assetTag})? Assets linked to tickets cannot be deleted.`)) {
                          deleteAsset.mutate(asset.id);
                        }
                      }}>
                      {deleteAsset.isPending && deleteAsset.variables === asset.id ? 'Deleting…' : 'Delete'}
                    </button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {assets.data.totalPages > 1 && (
            <div className="card-body">
              <Pagination page={assets.data.page} size={PAGE_SIZE}
                totalElements={assets.data.totalElements} onPageChange={setPage} />
            </div>
          )}
        </section>
      )}

      {creating && <AssetFormModal title="Add asset" onClose={() => setCreating(false)}
        onSaved={() => { setCreating(false); refresh(); }} />}
      {editing && <AssetFormModal title={`Edit ${editing.name}`} assetId={editing.id}
        onClose={() => setEditing(null)} onSaved={() => { setEditing(null); refresh(); }} />}
    </div>
  );
}

interface AssetDraft {
  name: string;
  assetTag: string;
  assetType: string;
  manufacturer: string;
  model: string;
  status: string;
  assignedUserId: string;
  purchaseDate: string;
  notes: string;
}

const emptyDraft: AssetDraft = {
  name: '', assetTag: '', assetType: '', manufacturer: '', model: '',
  status: 'IN_USE', assignedUserId: '', purchaseDate: '', notes: ''
};

function fromDetail(asset: AssetDetail): AssetDraft {
  return {
    name: asset.name,
    assetTag: asset.assetTag,
    assetType: asset.assetType,
    manufacturer: asset.manufacturer ?? '',
    model: asset.model ?? '',
    status: asset.status,
    assignedUserId: asset.assignedUserId?.toString() ?? '',
    purchaseDate: asset.purchaseDate ?? '',
    notes: asset.notes ?? ''
  };
}

function AssetFormModal({ title, assetId, onClose, onSaved }: {
  title: string; assetId?: number; onClose: () => void; onSaved: () => void;
}) {
  const [draft, setDraft] = useState<AssetDraft>(emptyDraft);
  const [error, setError] = useState<string | null>(null);
  const detail = useQuery({
    queryKey: ['asset', assetId],
    queryFn: () => apiGet<AssetDetail>(`/api/assets/${assetId}`),
    enabled: assetId !== undefined
  });
  const technicians = useQuery({
    queryKey: ['active-technicians'],
    queryFn: () => apiGet<UserSummary[]>('/api/users/technicians')
  });

  useEffect(() => {
    if (detail.data) setDraft(fromDetail(detail.data));
  }, [detail.data]);

  const mutation = useMutation({
    mutationFn: () => {
      const body = {
        ...draft,
        assignedUserId: draft.assignedUserId ? Number(draft.assignedUserId) : null,
        manufacturer: draft.manufacturer || null,
        model: draft.model || null,
        purchaseDate: draft.purchaseDate || null,
        notes: draft.notes || null
      };
      return assetId === undefined
        ? apiPost('/api/assets', body)
        : apiPut(`/api/assets/${assetId}`, body);
    },
    onSuccess: () => { pushToast('Asset saved.', 'success'); onSaved(); },
    onError: cause => setError((cause as Error).message)
  });

  function update<K extends keyof AssetDraft>(key: K, value: AssetDraft[K]) {
    setDraft(current => ({ ...current, [key]: value }));
  }

  return (
    <Modal open title={title} onClose={onClose} footer={
      <>
        <button className="btn" type="button" onClick={onClose}>Cancel</button>
        <button className="btn btn-primary" type="button"
          disabled={!draft.name.trim() || !draft.assetTag.trim() || !draft.assetType.trim() || mutation.isPending || detail.isLoading}
          onClick={() => { setError(null); mutation.mutate(); }}>
          {mutation.isPending ? 'Saving…' : 'Save asset'}
        </button>
      </>
    }>
      {assetId !== undefined && detail.isLoading
        ? <p role="status">Loading asset details…</p>
        : <>
      {detail.isError && <div className="form-error" role="alert">Could not load asset: {(detail.error as Error).message}</div>}
      {error && <div className="form-error" role="alert">{error}</div>}
      <div className="form">
        <div className="field"><label htmlFor="asset-name">Name</label>
          <input id="asset-name" value={draft.name} onChange={event => update('name', event.target.value)} required /></div>
        <div className="field"><label htmlFor="asset-tag">Asset tag</label>
          <input id="asset-tag" value={draft.assetTag} onChange={event => update('assetTag', event.target.value)} required /></div>
        <div className="field"><label htmlFor="asset-type">Type</label>
          <input id="asset-type" value={draft.assetType} onChange={event => update('assetType', event.target.value)} required /></div>
        <div className="field"><label htmlFor="asset-manufacturer">Manufacturer</label>
          <input id="asset-manufacturer" value={draft.manufacturer} onChange={event => update('manufacturer', event.target.value)} /></div>
        <div className="field"><label htmlFor="asset-model">Model</label>
          <input id="asset-model" value={draft.model} onChange={event => update('model', event.target.value)} /></div>
        <div className="field"><label htmlFor="asset-status-form">Status</label>
          <select id="asset-status-form" value={draft.status} onChange={event => update('status', event.target.value)}>
            {ASSET_STATUSES.map(item => <option key={item} value={item}>{item.replace('_', ' ')}</option>)}
          </select></div>
        <div className="field"><label htmlFor="asset-assignee">Assigned user</label>
          <select id="asset-assignee" value={draft.assignedUserId} onChange={event => update('assignedUserId', event.target.value)}>
            <option value="">Unassigned</option>
            {technicians.data?.map(person => <option key={person.id} value={person.id}>{person.fullName}</option>)}
            {draft.assignedUserId && !technicians.data?.some(person => person.id === Number(draft.assignedUserId)) &&
              <option value={draft.assignedUserId}>{detail.data?.assignedUserName ?? 'Current assignee'}</option>}
          </select>
          {technicians.isError && <span className="field-error">Could not load assignees: {(technicians.error as Error).message}</span>}
        </div>
        <div className="field"><label htmlFor="asset-purchase-date">Purchase date</label>
          <input id="asset-purchase-date" type="date" value={draft.purchaseDate}
            onChange={event => update('purchaseDate', event.target.value)} /></div>
        <div className="field"><label htmlFor="asset-notes">Notes</label>
          <textarea id="asset-notes" rows={3} value={draft.notes} onChange={event => update('notes', event.target.value)} /></div>
      </div>
        </>}
    </Modal>
  );
}
