export type TicketStatus = 'OPEN' | 'IN_PROGRESS' | 'AWAITING_CUSTOMER' | 'RESOLVED' | 'CLOSED';

export type TicketPriority = 'LOW' | 'NORMAL' | 'HIGH' | 'URGENT';

export type TicketCategory =
  | 'FLIGHT_BOOKING'
  | 'ROUND_TRIP'
  | 'MULTI_CITY'
  | 'MEALS'
  | 'CUTOFF'
  | 'CANCELLATION'
  | 'PAYMENT'
  | 'CHECKIN'
  | 'OTHER';

export type TicketAuthorRole = 'CUSTOMER' | 'SUPPORT' | 'SYSTEM';

export interface SupportTicketMessage {
  id: number;
  authorId: number | null;
  authorName: string;
  authorRole: TicketAuthorRole;
  body: string;
  internalNote: boolean;
  createdAt: string;
}

export interface SupportTicket {
  id: number;
  ticketReference: string;
  customerId: number;
  customerName: string;
  customerEmail: string;
  category: TicketCategory;
  subject: string;
  description: string;
  priority: TicketPriority;
  status: TicketStatus;
  bookingReference?: string | null;
  assignedAgentId?: number | null;
  assignedAgentName?: string | null;
  reopenCount: number;
  createdAt: string;
  updatedAt?: string | null;
  resolvedAt?: string | null;
  closedAt?: string | null;
  messageCount: number;
  canReply: boolean;
  canReopen: boolean;
  /** Valid next statuses for support agents; empty for customers. */
  allowedTransitions: TicketStatus[];
  /** Only populated on single-ticket reads. */
  messages?: SupportTicketMessage[];
}

export interface CreateTicketRequest {
  subject: string;
  category: string;
  description: string;
  bookingReference?: string;
  priority?: string;
}

export interface TicketPage {
  content: SupportTicket[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface TicketDashboard {
  total: number;
  open: number;
  inProgress: number;
  awaitingCustomer: number;
  resolved: number;
  closed: number;
  unassigned: number;
  assignedToMe: number;
}

export interface TicketListFilters {
  search?: string;
  status?: string;
  priority?: string;
  category?: string;
  assignment?: 'ALL' | 'MINE' | 'UNASSIGNED';
  sort?: 'NEWEST' | 'OLDEST' | 'UPDATED' | 'PRIORITY';
  page?: number;
  size?: number;
}

/** Human readable label for every lifecycle state used across the UI. */
export const TICKET_STATUS_LABELS: Record<TicketStatus, string> = {
  OPEN: 'Open',
  IN_PROGRESS: 'In Progress',
  AWAITING_CUSTOMER: 'Awaiting Customer',
  RESOLVED: 'Resolved',
  CLOSED: 'Closed'
};

export const TICKET_CATEGORY_LABELS: Record<TicketCategory, string> = {
  FLIGHT_BOOKING: 'Flight Booking',
  ROUND_TRIP: 'Round-Trip Flights',
  MULTI_CITY: 'Multi-City Legs',
  MEALS: 'Meals & Food',
  CUTOFF: '8h Cutoff Policy',
  CANCELLATION: 'Cancellation & Refund',
  PAYMENT: 'Payment & Invoices',
  CHECKIN: 'Check-in & Boarding',
  OTHER: 'Other Inquiry'
};
