import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { apiGet } from '../api/client';
import type { CategorySummary, PageResponse, TicketSummary, UserSummary } from '../api/types';
import { useAuth } from '../auth/useAuth';
import { StatusBadge } from '../components/StatusBadge';
import { PriorityBadge } from '../components/PriorityBadge';
import { Pagination } from '../components/Pagination';

interface Filters {
  q: string;
  status: string;
  priority: string;
  category: string;
  assigneeEmail: string;
}

const EMPTY: Filters = { q: '', status: '', priority: '', category: '', assigneeEmail: '' };

export function TicketListPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<Filters>(EMPTY);
  const [draft, setDraft] = useState<Filters>(EMPTY);

  const size = 20;

  const ticketQuery = useQuery({
    queryKey: ['tickets', page, size, filters],
    queryFn: () => apiGet<PageResponse<TicketSummary>>('/api/tickets', {
      ...filters,
      page, size
    })
  });

  const categoriesQuery = useQuery({
    queryKey: ['categories'],
    queryFn: () => apiGet<CategorySummary[]>('/api/categories'),
    staleTime: 5 * 60_000
  });

  const techniciansQuery = useQuery({
    queryKey: ['technicians'],
    queryFn: () => apiGet<UserSummary[]>('/api/users/technicians'),
    enabled: user?.role === 'TECHNICIAN' || user?.role === 'ADMIN',
    staleTime: 5 * 60_000
  });

  function applyFilters() {
    setPage(0);
    setFilters(draft);
  }
  function resetFilters() {
    setDraft(EMPTY); setFilters(EMPTY); setPage(0);
  }

  const content = ticketQuery.data?.content ?? [];
  const total = ticketQuery.data?.totalElements ?? 0;

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Tickets</h1>
          <p className="muted">
            {user?.role === 'REQUESTER' && 'Tickets you raised.'}
            {user?.role === 'TECHNICIAN' && 'The support queue.'}
            {user?.role === 'ADMIN'    && 'All tickets in the system.'}
          </p>
        </div>
        <Link to="/tickets/new" className="btn btn-primary">New ticket</Link>
      </div>

      <div className="filters">
        <div className="field">
          <label htmlFor="q">Search</label>
          <input id="q" placeholder="Ticket # or title"
            value={draft.q}
            onChange={e => setDraft({ ...draft, q: e.target.value })} />
        </div>
        <div className="field">
          <label htmlFor="status">Status</label>
          <select id="status" value={draft.status}
            onChange={e => setDraft({ ...draft, status: e.target.value })}>
            <option value="">Any</option>
            <option value="NEW">New</option>
            <option value="OPEN">Open</option>
            <option value="IN_PROGRESS">In progress</option>
            <option value="PENDING">Pending</option>
            <option value="RESOLVED">Resolved</option>
            <option value="CLOSED">Closed</option>
            <option value="REOPENED">Reopened</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="priority">Priority</label>
          <select id="priority" value={draft.priority}
            onChange={e => setDraft({ ...draft, priority: e.target.value })}>
            <option value="">Any</option>
            <option value="LOW">Low</option>
            <option value="MEDIUM">Medium</option>
            <option value="HIGH">High</option>
            <option value="URGENT">Urgent</option>
          </select>
        </div>
        <div className="field">
          <label htmlFor="category">Category</label>
          <select id="category" value={draft.category}
            onChange={e => setDraft({ ...draft, category: e.target.value })}>
            <option value="">Any</option>
            {(categoriesQuery.data ?? []).map(c => (
              <option key={c.id} value={c.name}>{c.name}</option>
            ))}
          </select>
        </div>
        {(user?.role === 'ADMIN' || user?.role === 'TECHNICIAN') && (
          <div className="field">
            <label htmlFor="assigneeEmail">Assignee</label>
            <select id="assigneeEmail" value={draft.assigneeEmail}
              onChange={e => setDraft({ ...draft, assigneeEmail: e.target.value })}>
              <option value="">Any</option>
              <option value="__unassigned__">(unassigned)</option>
              {(techniciansQuery.data ?? []).map(t => (
                <option key={t.id} value={t.email}>{t.fullName}</option>
              ))}
            </select>
          </div>
        )}
        <div className="field" style={{ alignSelf: 'end' }}>
          <div className="row" style={{ gap: 8 }}>
            <button className="btn btn-primary" onClick={applyFilters}>Apply</button>
            <button className="btn" onClick={resetFilters}>Reset</button>
          </div>
        </div>
      </div>

      {ticketQuery.isLoading && <p><span className="spinner" /> Loading tickets…</p>}
      {ticketQuery.error && <div className="alert alert-error">Could not load tickets.</div>}

      {ticketQuery.data && (
        <div className="card" style={{ padding: 0 }}>
          <div className="table-wrap">
            <table className="table" aria-label="Tickets">
              <thead>
                <tr>
                  <th>Ticket</th>
                  <th>Title</th>
                  <th>Status</th>
                  <th>Priority</th>
                  <th>Category</th>
                  <th>Requester</th>
                  <th>Assignee</th>
                  <th>Updated</th>
                </tr>
              </thead>
              <tbody>
                {content.length === 0 && (
                  <tr><td colSpan={8}><div className="empty">No tickets match these filters.</div></td></tr>
                )}
                {content.map((t) => (
                  <tr key={t.id} onClick={() => navigate(`/tickets/${t.id}`)} style={{ cursor: 'pointer' }}>
                    <td><code>{t.ticketNumber}</code></td>
                    <td>{t.title}</td>
                    <td><StatusBadge status={t.status} /></td>
                    <td><PriorityBadge priority={t.priority} /></td>
                    <td>{t.category}</td>
                    <td>{t.requesterName}</td>
                    <td>{t.assignedToName ?? <span className="muted">—</span>}</td>
                    <td>{new Date(t.updatedAt).toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination
            page={page}
            size={size}
            totalElements={total}
            onPageChange={setPage}
          />
        </div>
      )}
    </div>
  );
}
