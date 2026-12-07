/**
 * Type definitions mirroring the backend DTOs. Keeping them in a
 * separate file makes them easy to diff against the OpenAPI spec
 * and lets feature code stay free of `any`.
 */

export type Role = 'REQUESTER' | 'TECHNICIAN' | 'ADMIN';

export type TicketStatus =
  | 'NEW'
  | 'OPEN'
  | 'IN_PROGRESS'
  | 'PENDING'
  | 'RESOLVED'
  | 'CLOSED'
  | 'REOPENED';

export type TicketPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export interface UserDetail {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface UserSummary {
  id: number;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
}

export interface CategorySummary {
  id: number;
  name: string;
  description: string;
  active: boolean;
}

export interface AssetSummary {
  id: number;
  name: string;
  assetTag: string;
  assetType: string;
  manufacturer: string | null;
  model: string | null;
  status: string;
  assignedUserId: number | null;
  assignedUserName: string | null;
}

export interface AssetDetail extends AssetSummary {
  purchaseDate: string | null;
  notes: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface TicketSummary {
  id: number;
  ticketNumber: string;
  title: string;
  status: TicketStatus;
  priority: TicketPriority;
  category: string;
  requesterId: number;
  requesterName: string;
  assignedToId: number | null;
  assignedToName: string | null;
  assetId: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface TicketDetail extends Omit<TicketSummary, 'requesterId' | 'requesterName' | 'assignedToId' | 'assignedToName' | 'assetId' | 'category' | 'priority' | 'status'> {
  description: string;
  status: TicketStatus;
  priority: TicketPriority;
  category: string;
  requesterId: number;
  requesterName: string;
  assignedToId: number | null;
  assignedToName: string | null;
  assetId: number | null;
  assetTag: string | null;
  assetName: string | null;
  resolutionNotes: string | null;
  createdAt: string;
  updatedAt: string;
  resolvedAt: string | null;
  closedAt: string | null;
}

export interface CommentView {
  id: number;
  authorId: number;
  authorName: string;
  body: string;
  internal: boolean;
  createdAt: string;
}

export interface HistoryEntry {
  id: number;
  actorId: number | null;
  actorName: string | null;
  action: string;
  fromValue: string | null;
  toValue: string | null;
  note: string | null;
  createdAt: string;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DashboardSummary {
  openTickets: number;
  resolvedOrClosedTickets: number;
  unassignedOpenTickets: number;
  byPriority: { name: string; value: number }[];
  byCategory: { name: string; value: number }[];
  technicianWorkload: { technicianId: number; fullName: string; openCount: number }[];
  avgResolutionHoursLast30d: number | null;
  myQueue: Record<string, number>;
}

export interface ApiProblem {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
  errors?: Record<string, string[]>;
}
