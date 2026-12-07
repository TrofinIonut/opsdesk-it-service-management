import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { useParams, useNavigate, Link } from 'react-router-dom';
import { apiGet, apiPost, apiPut } from '../api/client';
import type { CommentView, HistoryEntry, TicketDetail, UserSummary } from '../api/types';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/StatusBadge';
import { PriorityBadge } from '../components/PriorityBadge';
import { Modal } from '../components/Modal';
import { pushToast } from '../components/toastBus';

export function TicketDetailPage() {
  const { id } = useParams();
  const ticketId = Number(id);
  const { user } = useAuth();
  const navigate = useNavigate();
  const qc = useQueryClient();

  const ticket = useQuery({
    queryKey: ['ticket', ticketId],
    queryFn: () => apiGet<TicketDetail>(`/api/tickets/${ticketId}`),
    enabled: Number.isFinite(ticketId)
  });
  const comments = useQuery({
    queryKey: ['ticket', ticketId, 'comments'],
    queryFn: () => apiGet<CommentView[]>(`/api/tickets/${ticketId}/comments`),
    enabled: Number.isFinite(ticketId)
  });
  const history = useQuery({
    queryKey: ['ticket', ticketId, 'history'],
    queryFn: () => apiGet<HistoryEntry[]>(`/api/tickets/${ticketId}/history`),
    enabled: Number.isFinite(ticketId)
  });
  const technicians = useQuery({
    queryKey: ['technicians'],
    queryFn: () => apiGet<UserSummary[]>('/api/users/technicians'),
    enabled: !!user && (user.role === 'ADMIN' || user.role === 'TECHNICIAN')
  });

  const [commentBody, setCommentBody] = useState('');
  const [commentInternal, setCommentInternal] = useState(false);
  const [showResolve, setShowResolve] = useState(false);
  const [resolution, setResolution] = useState('');
  const [reopenNote, setReopenNote] = useState('');
  const [showReopen, setShowReopen] = useState(false);
  const [assignTo, setAssignTo] = useState<string>('');

  const invalidateAll = () => {
    qc.invalidateQueries({ queryKey: ['ticket', ticketId] });
    qc.invalidateQueries({ queryKey: ['ticket', ticketId, 'comments'] });
    qc.invalidateQueries({ queryKey: ['ticket', ticketId, 'history'] });
    qc.invalidateQueries({ queryKey: ['tickets'] });
    qc.invalidateQueries({ queryKey: ['dashboard'] });
  };

  const commentMutation = useMutation({
    mutationFn: (body: { body: string; internal: boolean }) =>
      apiPost<CommentView>(`/api/tickets/${ticketId}/comments`, body),
    onSuccess: () => {
      setCommentBody(''); setCommentInternal(false);
      invalidateAll();
      pushToast('Comment posted.', 'success');
    },
    onError: () => pushToast('Could not post the comment.', 'error')
  });

  const actionMutation = useMutation({
    mutationFn: (req: { action: string; value?: string; note?: string }) =>
      apiPost<TicketDetail>(`/api/tickets/${ticketId}/actions`, req),
    onSuccess: () => {
      invalidateAll();
      pushToast('Ticket updated.', 'success');
    },
    onError: () => pushToast('Action not allowed.', 'error')
  });

  const editMutation = useMutation({
    mutationFn: (req: Partial<TicketDetail>) =>
      apiPut<TicketDetail>(`/api/tickets/${ticketId}`, {
        title: req.title,
        description: req.description,
        category: req.category,
        priority: req.priority,
        assetId: req.assetId
      }),
    onSuccess: () => {
      invalidateAll();
      pushToast('Ticket saved.', 'success');
    },
    onError: () => pushToast('Could not save changes.', 'error')
  });

  if (ticket.isLoading) return <p><span className="spinner" /> Loading ticket…</p>;
  if (ticket.error || !ticket.data) return <div className="alert alert-error">Could not load this ticket.</div>;

  const t = ticket.data;
  const isStaff = user?.role === 'TECHNICIAN' || user?.role === 'ADMIN';
  const canEditHeader = user?.role === 'ADMIN' || (t.requesterId === user?.id && t.status === 'NEW');
  const canResolve = isStaff && t.status !== 'RESOLVED' && t.status !== 'CLOSED';
  const canReopen  = (t.status === 'RESOLVED' || t.status === 'CLOSED' || t.status === 'REOPENED') && (isStaff || t.requesterId === user?.id);
  const canClaim   = isStaff && !t.assignedToId;

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <p className="muted"><Link to="/tickets">← Back to tickets</Link></p>
          <h1>{t.title}</h1>
          <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
            <code>{t.ticketNumber}</code>
            <StatusBadge status={t.status} />
            <PriorityBadge priority={t.priority} />
            <span className="role-tag">{t.category}</span>
          </div>
        </div>
        <div className="row" style={{ gap: 8, flexWrap: 'wrap' }}>
          {canClaim && (
            <button className="btn" onClick={() => actionMutation.mutate({ action: 'CLAIM' })}>
              Claim ticket
            </button>
          )}
          {canResolve && (
            <button className="btn btn-primary" onClick={() => setShowResolve(true)}>Resolve</button>
          )}
          {canReopen && (
            <button className="btn" onClick={() => setShowReopen(true)}>Reopen</button>
          )}
        </div>
      </div>

      <div className="grid cards-3" style={{ gridTemplateColumns: '2fr 1fr' }}>
        <div className="card">
          <div className="card-title"><h2>Conversation</h2></div>
          <ul className="timeline" aria-label="Conversation history">
            {(comments.data ?? []).map(c => (
              <li key={c.id}>
                <strong>{c.authorName}</strong>
                {c.internal && <span className="badge" style={{ background: 'var(--color-warning-soft)', color: 'var(--color-warning)', marginLeft: 6 }}>INTERNAL</span>}
                <div className="meta">{new Date(c.createdAt).toLocaleString()}</div>
                <div style={{ whiteSpace: 'pre-wrap' }}>{c.body}</div>
              </li>
            ))}
            {(comments.data ?? []).length === 0 && <li><span className="muted">No comments yet.</span></li>}
          </ul>

          <div className="divider" />

          <form onSubmit={e => {
            e.preventDefault();
            if (!commentBody.trim()) return;
            commentMutation.mutate({ body: commentBody, internal: commentInternal });
          }}>
            <div className="field">
              <label htmlFor="comment">Add a comment</label>
              <textarea id="comment" rows={4} value={commentBody}
                onChange={e => setCommentBody(e.target.value)} required />
            </div>
            <div className="row between" style={{ flexWrap: 'wrap', gap: 12 }}>
              {isStaff && (
                <label className="checkbox-row">
                  <input type="checkbox" checked={commentInternal}
                    onChange={e => setCommentInternal(e.target.checked)} />
                  Internal note (hidden from requester)
                </label>
              )}
              <button className="btn btn-primary" disabled={commentMutation.isPending}>
                {commentMutation.isPending ? 'Posting…' : 'Post comment'}
              </button>
            </div>
          </form>
        </div>

        <div className="stack">
          <div className="card">
            <div className="card-title"><h2>Details</h2></div>
            <dl className="stack" style={{ gap: 8 }}>
              <Field label="Requester" value={`${t.requesterName} (#${t.requesterId})`} />
              <Field label="Assignee" value={t.assignedToName ?? 'Unassigned'} />
              <Field label="Asset" value={t.assetName ? `${t.assetTag} — ${t.assetName}` : 'None'} />
              <Field label="Created" value={new Date(t.createdAt).toLocaleString()} />
              <Field label="Updated" value={new Date(t.updatedAt).toLocaleString()} />
              {t.resolvedAt && <Field label="Resolved at" value={new Date(t.resolvedAt).toLocaleString()} />}
              {t.closedAt   && <Field label="Closed at"   value={new Date(t.closedAt).toLocaleString()} />}
              {t.resolutionNotes && <Field label="Resolution" value={t.resolutionNotes} />}
            </dl>
          </div>

          {isStaff && (
            <div className="card">
              <div className="card-title"><h2>Actions</h2></div>
              <div className="stack">
                <div className="field">
                  <label htmlFor="status">Move to status</label>
                  <select id="status" defaultValue=""
                    onChange={e => {
                      const v = e.target.value; if (!v) return;
                      actionMutation.mutate({ action: 'STATUS', value: v });
                      e.currentTarget.value = '';
                    }}>
                    <option value="">Choose…</option>
                    <option value="OPEN">Open</option>
                    <option value="IN_PROGRESS">In progress</option>
                    <option value="PENDING">Pending</option>
                    <option value="RESOLVED">Resolved</option>
                    <option value="CLOSED">Closed</option>
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="priority">Change priority</label>
                  <select id="priority" defaultValue=""
                    onChange={e => {
                      const v = e.target.value; if (!v) return;
                      actionMutation.mutate({ action: 'PRIORITY', value: v });
                      e.currentTarget.value = '';
                    }}>
                    <option value="">Choose…</option>
                    <option value="LOW">Low</option>
                    <option value="MEDIUM">Medium</option>
                    <option value="HIGH">High</option>
                    <option value="URGENT">Urgent</option>
                  </select>
                </div>
                <div className="field">
                  <label htmlFor="assignTo">Assign technician</label>
                  <select id="assignTo" value={assignTo}
                    onChange={e => setAssignTo(e.target.value)}>
                    <option value="">Choose…</option>
                    {t.assignedToId != null && <option value="__unassign__">(Unassign)</option>}
                    {(technicians.data ?? []).map(u => (
                      <option key={u.id} value={String(u.id)}>{u.fullName}</option>
                    ))}
                  </select>
                  <button className="btn btn-sm" style={{ alignSelf: 'flex-start', marginTop: 8 }}
                    disabled={!assignTo}
                    onClick={() => {
                      if (!assignTo) return;
                      const v = assignTo === '__unassign__' ? '' : assignTo;
                      actionMutation.mutate({ action: 'ASSIGN', value: v });
                      setAssignTo('');
                    }}>
                    Update assignment
                  </button>
                </div>
              </div>
            </div>
          )}

          {canEditHeader && (
            <div className="card">
              <div className="card-title"><h2>Edit details</h2></div>
              <EditForm
                ticket={t}
                busy={editMutation.isPending}
                onSubmit={(req) => editMutation.mutate(req)}
                onCancel={() => navigate(0)}
              />
            </div>
          )}
        </div>
      </div>

      <div className="card">
        <div className="card-title"><h2>Activity history</h2></div>
        {(history.data ?? []).length === 0 ? (
          <div className="empty">No activity recorded yet.</div>
        ) : (
          <ul className="timeline" aria-label="Activity history">
            {(history.data ?? []).map(h => (
              <li key={h.id}>
                <strong>{h.actorName ?? 'System'}</strong>
                <span className="meta"> · {humanize(h.action)}</span>
                <div className="meta">{new Date(h.createdAt).toLocaleString()}</div>
                {(h.fromValue || h.toValue) && (
                  <div>{h.fromValue ?? '∅'} → {h.toValue ?? '∅'}</div>
                )}
                {h.note && <div className="muted">{h.note}</div>}
              </li>
            ))}
          </ul>
        )}
      </div>

      <Modal
        open={showResolve}
        title={`Resolve ${t.ticketNumber}`}
        onClose={() => setShowResolve(false)}
        footer={
          <>
            <button className="btn" onClick={() => setShowResolve(false)}>Cancel</button>
            <button className="btn btn-primary"
              disabled={!resolution.trim() || actionMutation.isPending}
              onClick={() => {
                actionMutation.mutate({ action: 'RESOLVE', note: resolution });
                setShowResolve(false);
                setResolution('');
              }}>
              Resolve ticket
            </button>
          </>
        }
      >
        <div className="field">
          <label htmlFor="resolution">Resolution notes</label>
          <textarea id="resolution" rows={5} value={resolution}
            onChange={e => setResolution(e.target.value)}
            placeholder="What was done to resolve the issue?" />
        </div>
      </Modal>

      <Modal
        open={showReopen}
        title={`Reopen ${t.ticketNumber}`}
        onClose={() => setShowReopen(false)}
        footer={
          <>
            <button className="btn" onClick={() => setShowReopen(false)}>Cancel</button>
            <button className="btn btn-primary" disabled={actionMutation.isPending}
              onClick={() => {
                actionMutation.mutate({ action: 'REOPEN', note: reopenNote || 'Reopened' });
                setShowReopen(false); setReopenNote('');
              }}>
              Reopen
            </button>
          </>
        }
      >
        <div className="field">
          <label htmlFor="reopenNote">Reason (optional)</label>
          <textarea id="reopenNote" rows={4} value={reopenNote}
            onChange={e => setReopenNote(e.target.value)} />
        </div>
      </Modal>
    </div>
  );
}

function Field({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="muted" style={{ fontSize: 12 }}>{label}</dt>
      <dd style={{ margin: 0, fontWeight: 500 }}>{value}</dd>
    </div>
  );
}

function EditForm({
  ticket, busy, onSubmit, onCancel
}: {
  ticket: TicketDetail;
  busy: boolean;
  onSubmit: (req: Partial<TicketDetail>) => void;
  onCancel: () => void;
}) {
  const [title, setTitle] = useState(ticket.title);
  const [description, setDescription] = useState(ticket.description);
  const [priority, setPriority] = useState(ticket.priority);
  const [category, setCategory] = useState(ticket.category);

  return (
    <div className="form">
      <div className="field">
        <label htmlFor="edit-title">Title</label>
        <input id="edit-title" value={title} onChange={e => setTitle(e.target.value)} />
      </div>
      <div className="field">
        <label htmlFor="edit-desc">Description</label>
        <textarea id="edit-desc" rows={5} value={description} onChange={e => setDescription(e.target.value)} />
      </div>
      <div className="row" style={{ gap: 12 }}>
        <div className="field" style={{ flex: 1 }}>
          <label htmlFor="edit-cat">Category</label>
          <input id="edit-cat" value={category} onChange={e => setCategory(e.target.value)} />
        </div>
        <div className="field" style={{ flex: 1 }}>
          <label htmlFor="edit-pri">Priority</label>
          <select id="edit-pri" value={priority} onChange={e => setPriority(e.target.value as TicketDetail['priority'])}>
            <option value="LOW">Low</option>
            <option value="MEDIUM">Medium</option>
            <option value="HIGH">High</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>
      </div>
      <div className="row end">
        <button type="button" className="btn" onClick={onCancel}>Discard</button>
        <button type="button" className="btn btn-primary" disabled={busy}
          onClick={() => onSubmit({
            title, description, priority, category, assetId: ticket.assetId
          })}>
          {busy ? 'Saving…' : 'Save changes'}
        </button>
      </div>
    </div>
  );
}

function humanize(action: string): string {
  return action.toLowerCase().split('_').map(p => p[0].toUpperCase() + p.slice(1)).join(' ');
}
