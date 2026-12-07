import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { apiGet, apiPost, apiPut } from '../api/client';
import type { PageResponse, UserSummary, Role } from '../api/types';
import { Modal } from '../components/Modal';
import { pushToast } from '../components/toastBus';

const ROLES: Role[] = ['REQUESTER', 'TECHNICIAN', 'ADMIN'];

export function UsersPage() {
  const qc = useQueryClient();
  const [page, setPage] = useState(0);
  const [q, setQ] = useState('');
  const [role, setRole] = useState<string>('');
  const [active, setActive] = useState<string>('');
  const size = 20;

  const [creating, setCreating] = useState(false);
  const [editing, setEditing] = useState<UserSummary | null>(null);
  const [resetting, setResetting] = useState<UserSummary | null>(null);

  const query = useQuery({
    queryKey: ['users', page, size, q, role, active],
    queryFn: () => apiGet<PageResponse<UserSummary>>('/api/users', {
      q, role: role || null, active: active === '' ? null : active === 'true', page, size
    })
  });

  const setActiveMutation = useMutation({
    mutationFn: ({ id, value }: { id: number; value: boolean }) =>
      apiPost<UserSummary>(`/api/users/${id}/active`, undefined, { value }),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ['users'] }); pushToast('Account updated.', 'success'); },
    onError: () => pushToast('Could not update account.', 'error')
  });

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Users</h1>
          <p className="muted">Manage accounts, roles and access.</p>
        </div>
        <button className="btn btn-primary" onClick={() => setCreating(true)}>Add user</button>
      </div>

      <div className="filters">
        <div className="field">
          <label htmlFor="q">Search</label>
          <input id="q" placeholder="Email or name" value={q} onChange={e => setQ(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="role">Role</label>
          <select id="role" value={role} onChange={e => setRole(e.target.value)}>
            <option value="">Any</option>
            {ROLES.map(r => <option key={r} value={r}>{r}</option>)}
          </select>
        </div>
        <div className="field">
          <label htmlFor="active">Status</label>
          <select id="active" value={active} onChange={e => setActive(e.target.value)}>
            <option value="">Any</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
        <div className="field" style={{ alignSelf: 'end' }}>
          <button className="btn" onClick={() => { setPage(0); qc.invalidateQueries({ queryKey: ['users'] }); }}>Apply</button>
        </div>
      </div>

      {query.isLoading && <p><span className="spinner" /> Loading users…</p>}
      {query.error && <div className="alert alert-error">Could not load users.</div>}

      {query.data && (
        <div className="card" style={{ padding: 0 }}>
          <div className="table-wrap">
            <table className="table">
              <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th /></tr></thead>
              <tbody>
                {query.data.content.length === 0 && (
                  <tr><td colSpan={5}><div className="empty">No users match.</div></td></tr>
                )}
                {query.data.content.map(u => (
                  <tr key={u.id}>
                    <td>{u.fullName}</td>
                    <td>{u.email}</td>
                    <td><span className="role-tag">{u.role}</span></td>
                    <td>{u.active ? <span className="badge" style={{ background: 'var(--color-success-soft)', color: 'var(--color-success)' }}>Active</span>
                                : <span className="badge" style={{ background: 'var(--color-danger-soft)', color: 'var(--color-danger)' }}>Inactive</span>}</td>
                    <td className="actions">
                      <button className="btn btn-sm" onClick={() => setEditing(u)}>Edit</button>{' '}
                      <button className="btn btn-sm" onClick={() => setResetting(u)}>Reset PW</button>{' '}
                      <button className="btn btn-sm"
                        onClick={() => setActiveMutation.mutate({ id: u.id, value: !u.active })}>
                        {u.active ? 'Deactivate' : 'Activate'}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="row between" style={{ padding: '12px 16px' }}>
            <span className="muted">{query.data.totalElements} users</span>
            <div className="row">
              <button className="btn" disabled={page <= 0} onClick={() => setPage(p => p - 1)}>Previous</button>
              <button className="btn" disabled={page >= query.data.totalPages - 1} onClick={() => setPage(p => p + 1)}>Next</button>
            </div>
          </div>
        </div>
      )}

      <CreateUserModal
        open={creating}
        onClose={() => setCreating(false)}
        onCreated={() => { setCreating(false); qc.invalidateQueries({ queryKey: ['users'] }); }}
      />
      {editing && (
        <EditUserModal
          user={editing}
          onClose={() => setEditing(null)}
          onSaved={() => { setEditing(null); qc.invalidateQueries({ queryKey: ['users'] }); }}
        />
      )}
      {resetting && (
        <ResetPasswordModal
          user={resetting}
          onClose={() => setResetting(null)}
        />
      )}
    </div>
  );
}

function CreateUserModal({ open, onClose, onCreated }: { open: boolean; onClose: () => void; onCreated: () => void; }) {
  const [email, setEmail] = useState('');
  const [fullName, setFullName] = useState('');
  const [role, setRole] = useState<Role>('REQUESTER');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState<string | null>(null);
  const mutation = useMutation({
    mutationFn: () => apiPost('/api/users', { email, fullName, role, password }),
    onSuccess: () => { pushToast('User created.', 'success'); onCreated(); reset(); },
    onError: (e) => setErr((e as Error).message)
  });
  function reset() { setEmail(''); setFullName(''); setRole('REQUESTER'); setPassword(''); setErr(null); }

  return (
    <Modal
      open={open}
      title="Create user"
      onClose={() => { onClose(); reset(); }}
      footer={
        <>
          <button className="btn" onClick={() => { onClose(); reset(); }}>Cancel</button>
          <button className="btn btn-primary"
            disabled={!email || !fullName || !password || mutation.isPending}
            onClick={() => { setErr(null); mutation.mutate(); }}>
            {mutation.isPending ? 'Creating…' : 'Create user'}
          </button>
        </>
      }
    >
      {err && <div className="form-error">{err}</div>}
      <div className="form">
        <div className="field">
          <label htmlFor="create-user-full-name">Full name</label>
          <input id="create-user-full-name" value={fullName} onChange={e => setFullName(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="create-user-email">Email</label>
          <input id="create-user-email" type="email" value={email} onChange={e => setEmail(e.target.value)} />
        </div>
        <div className="field">
          <label htmlFor="create-user-role">Role</label>
          <select id="create-user-role" value={role} onChange={e => setRole(e.target.value as Role)}>
            {ROLES.map(r => <option key={r} value={r}>{r}</option>)}
          </select>
        </div>
        <div className="field">
          <label htmlFor="create-user-password">Initial password</label>
          <input id="create-user-password" type="password" value={password} onChange={e => setPassword(e.target.value)}
            placeholder="Min 8 chars, 1 letter, 1 digit" />
        </div>
      </div>
    </Modal>
  );
}

function EditUserModal({ user, onClose, onSaved }: { user: UserSummary; onClose: () => void; onSaved: () => void; }) {
  const [fullName, setFullName] = useState(user.fullName);
  const [email, setEmail] = useState(user.email);
  const [role, setRole] = useState<Role>(user.role);
  const [active, setActive] = useState<boolean>(user.active);
  const [err, setErr] = useState<string | null>(null);
  const mutation = useMutation({
    mutationFn: () => apiPut(`/api/users/${user.id}`, { email, fullName, role, active }),
    onSuccess: () => { pushToast('User updated.', 'success'); onSaved(); },
    onError: (e) => setErr((e as Error).message)
  });

  return (
    <Modal
      open
      title={`Edit ${user.fullName}`}
      onClose={onClose}
      footer={
        <>
          <button className="btn" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={mutation.isPending}
            onClick={() => { setErr(null); mutation.mutate(); }}>
            {mutation.isPending ? 'Saving…' : 'Save'}
          </button>
        </>
      }
    >
      {err && <div className="form-error">{err}</div>}
      <div className="form">
        <div className="field"><label htmlFor={`edit-user-name-${user.id}`}>Full name</label>
          <input id={`edit-user-name-${user.id}`} value={fullName} onChange={e => setFullName(e.target.value)} /></div>
        <div className="field"><label htmlFor={`edit-user-email-${user.id}`}>Email</label>
          <input id={`edit-user-email-${user.id}`} value={email} onChange={e => setEmail(e.target.value)} /></div>
        <div className="field"><label htmlFor={`edit-user-role-${user.id}`}>Role</label>
          <select id={`edit-user-role-${user.id}`} value={role} onChange={e => setRole(e.target.value as Role)}>
            {ROLES.map(r => <option key={r} value={r}>{r}</option>)}
          </select></div>
        <div className="field"><label className="checkbox-row">
          <input type="checkbox" checked={active} onChange={e => setActive(e.target.checked)} />
          Account active
        </label></div>
      </div>
    </Modal>
  );
}

function ResetPasswordModal({ user, onClose }: { user: UserSummary; onClose: () => void }) {
  const [pw, setPw] = useState('');
  const [err, setErr] = useState<string | null>(null);
  const mutation = useMutation({
    mutationFn: () => apiPost(`/api/users/${user.id}/password`, { newPassword: pw }),
    onSuccess: () => { pushToast('Password reset.', 'success'); onClose(); },
    onError: (e) => setErr((e as Error).message)
  });

  return (
    <Modal
      open
      title={`Reset password for ${user.fullName}`}
      onClose={onClose}
      footer={
        <>
          <button className="btn" onClick={onClose}>Cancel</button>
          <button className="btn btn-primary" disabled={!pw || mutation.isPending}
            onClick={() => { setErr(null); mutation.mutate(); }}>
            {mutation.isPending ? 'Saving…' : 'Reset password'}
          </button>
        </>
      }
    >
      {err && <div className="form-error">{err}</div>}
      <div className="field">
          <label htmlFor={`reset-user-password-${user.id}`}>New password</label>
          <input id={`reset-user-password-${user.id}`} type="password" value={pw} onChange={e => setPw(e.target.value)}
          placeholder="Min 8 chars, 1 letter, 1 digit" />
      </div>
    </Modal>
  );
}
