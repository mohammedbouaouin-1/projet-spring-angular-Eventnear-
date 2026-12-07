import { EventItem } from './event.models';

export type QuoteRequestStatus = 'SENT' | 'QUOTED' | 'DECLINED' | 'CANCELLED' | 'EXPIRED';
export type ProposalStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'EXPIRED';
export type BookingStatus = 'PENDING_CONFIRMATION' | 'CONFIRMED' | 'CANCELLED' | 'COMPLETED';

export interface QuoteRequestItem {
  id: number;
  eventId: number;
  eventTitle: string;
  eventServiceId: number;
  categoryName: string;
  professionalId: number;
  professionalName: string;
  serviceId?: number | null;
  serviceTitle?: string | null;
  organizerName: string;
  requestedDate: string;
  guestCount: number;
  budgetHint?: number | null;
  message?: string | null;
  status: QuoteRequestStatus;
  createdAt: string;
}

export interface ProposalItem {
  id: number;
  quoteRequestId: number;
  eventId: number;
  eventTitle: string;
  eventServiceId: number;
  categoryName: string;
  professionalId: number;
  professionalName: string;
  proposedPrice: number;
  includedServices: string;
  conditions?: string | null;
  message?: string | null;
  validUntil: string;
  status: ProposalStatus;
  createdAt: string;
}

export interface BookingHistoryItem {
  id: number;
  previousStatus?: BookingStatus | null;
  newStatus: BookingStatus;
  changedByName: string;
  reason?: string | null;
  changedAt: string;
}

export interface BookingItem {
  id: number;
  proposalId: number;
  eventId: number;
  eventTitle: string;
  eventServiceId: number;
  categoryName: string;
  professionalId: number;
  professionalName: string;
  organizerName: string;
  agreedPrice: number;
  eventDate: string;
  status: BookingStatus;
  cancellationReason?: string | null;
  confirmedAt?: string | null;
  completedAt?: string | null;
  cancelledAt?: string | null;
  createdAt: string;
  reviewed: boolean;
  history: BookingHistoryItem[];
}

export interface BudgetSummary {
  totalBudget: number;
  confirmedAmount: number;
  pendingAmount: number;
  remainingBudget: number;
  usedPercentage: number;
  overBudget: boolean;
  atRisk: boolean;
}

export interface EventPlannerData {
  event: EventItem;
  budget: BudgetSummary;
  quoteRequests: QuoteRequestItem[];
  proposals: ProposalItem[];
  bookings: BookingItem[];
}

export interface NotificationItem {
  id: number;
  type: string;
  title: string;
  message: string;
  referenceType?: string | null;
  referenceId?: number | null;
  isRead: boolean;
  createdAt: string;
}
