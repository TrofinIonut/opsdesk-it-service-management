import { useQuery } from '@tanstack/react-query';
import { apiGet } from '../api/client';
import type { DashboardSummary } from '../api/types';
import { BarChart } from '../components/BarChart';
import { useAuth } from '../auth/useAuth';
import { Link } from 'react-router-dom';

export function DashboardPage() {
  const { user } = useAuth();
  const isRequester = user?.role === 'REQUESTER';
  const { data, isLoading, error } = useQuery({
    queryKey: ['dashboard'],
    queryFn: () => apiGet<DashboardSummary>('/api/dashboard')
  });

  return (
    <div className="stack">
      <div className="page-header">
        <div>
          <h1>Welcome back{user ? `, ${user.fullName.split(' ')[0]}` : ''}.</h1>
          <p className="muted">
            {user?.role === 'REQUESTER' && 'Track your open requests and recent activity.'}
            {user?.role === 'TECHNICIAN' && 'Your queue and the broader support workload.'}
            {user?.role === 'ADMIN'    && 'Operational overview of the helpdesk.'}
          </p>
        </div>
        <Link to="/tickets/new" className="btn btn-primary">New ticket</Link>
      </div>

      {isLoading && <p><span className="spinner" /> Loading dashboard…</p>}
      {error && <div className="alert alert-error" role="alert">Could not load dashboard.</div>}

      {data && (
        <>
          <div className={`grid ${isRequester ? 'cards-3' : 'cards-4'}`}>
            <Stat label={isRequester ? 'Your open requests' : 'Open'} value={data.openTickets} />
            <Stat label={isRequester ? 'Your resolved / closed requests' : 'Resolved / Closed'} value={data.resolvedOrClosedTickets} />
            {!isRequester && <Stat label="Unassigned open" value={data.unassignedOpenTickets} />}
            <Stat
              label={isRequester ? 'Your average resolution (last 30d)' : 'Avg resolution (last 30d)'}
              value={data.avgResolutionHoursLast30d != null && data.avgResolutionHoursLast30d >= 0 ? `${data.avgResolutionHoursLast30d.toFixed(1)} h` : '—'}
            />
          </div>

          <div className={`grid ${isRequester ? 'cards-2' : 'cards-3'}`}>
            <div className="card">
              <div className="card-title"><h2>{isRequester ? 'Your tickets by priority' : 'Tickets by priority'}</h2></div>
              <BarChart items={data.byPriority} label={isRequester ? undefined : 'Across all statuses'} />
            </div>
            <div className="card">
              <div className="card-title"><h2>{isRequester ? 'Your tickets by category' : 'Tickets by category'}</h2></div>
              <BarChart items={data.byCategory} />
            </div>
            {!isRequester && <div className="card">
              <div className="card-title"><h2>Technician workload</h2></div>
              {data.technicianWorkload.length === 0
                ? <div className="empty">No assigned tickets right now.</div>
                : <BarChart items={data.technicianWorkload.map(t => ({ name: t.fullName, value: t.openCount }))} />
              }
            </div>}
          </div>

          {!isRequester && <div className="card">
            <div className="card-title">
              <h2>My queue</h2>
              <Link to="/tickets" className="btn btn-sm">Open tickets</Link>
            </div>
            <div className="row" style={{ gap: 24, flexWrap: 'wrap' }}>
              <Stat inline label="Assigned to me (open)" value={data.myQueue.myOpen ?? 0} />
              <Stat inline label="Unassigned in queue" value={data.myQueue.unassignedOpen ?? 0} />
            </div>
          </div>}
        </>
      )}
    </div>
  );
}

function Stat({ label, value, inline = false }: { label: string; value: string | number; inline?: boolean }) {
  return (
    <div className={inline ? 'stack' : 'card'}>
      {!inline && <div className="muted" style={{ fontSize: 12 }}>{label}</div>}
      <div style={{ fontSize: inline ? 18 : 28, fontWeight: 700 }}>{value}</div>
      {inline && <div className="muted" style={{ fontSize: 12 }}>{label}</div>}
    </div>
  );
}
