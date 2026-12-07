import type { TicketStatus } from '../api/types';

export function StatusBadge({ status }: { status: TicketStatus | string }) {
  return <span className={`badge status-${status}`}>{status.replace('_', ' ')}</span>;
}
