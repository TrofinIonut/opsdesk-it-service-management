import type { TicketPriority } from '../api/types';

export function PriorityBadge({ priority }: { priority: TicketPriority | string }) {
  return <span className={`badge priority-${priority}`}>{priority}</span>;
}
