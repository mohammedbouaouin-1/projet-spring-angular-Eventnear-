import { UserRole } from '../models/auth.models';
import { EventServiceStatus, EventStatus } from '../models/event.models';
import { BookingStatus, ProposalStatus, QuoteRequestStatus } from '../models/planner.models';
import { ModerationStatus, PriceType, VerificationStatus } from '../models/professional.models';

const CATEGORY_PHOTOS = new Set([
  'salle',
  'traiteur',
  'dj-animation',
  'photo-video',
  'decoration',
  'patisserie',
  'audiovisuel',
  'transport'
]);

const AMOUNT_FORMATTER = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 0 });
const LONG_DATE_FORMATTER = new Intl.DateTimeFormat('fr-FR', {
  day: 'numeric',
  month: 'long',
  year: 'numeric'
});

const ROLE_LABELS: Record<UserRole, string> = {
  ORGANIZER: 'Organisateur',
  PROFESSIONAL: 'Professionnel',
  ADMIN: 'Administrateur'
};

const EVENT_STATUS_LABELS: Record<EventStatus, string> = {
  PLANNING: 'En préparation',
  CONFIRMED: 'Confirmé',
  COMPLETED: 'Terminé',
  CANCELLED: 'Annulé'
};

const EVENT_SERVICE_STATUS_LABELS: Record<EventServiceStatus, string> = {
  TO_SEARCH: 'À rechercher',
  QUOTE_REQUESTED: 'Demande envoyée',
  PROPOSAL_RECEIVED: 'Devis reçu',
  PENDING_CONFIRMATION: 'En attente de confirmation',
  CONFIRMED: 'Confirmé'
};

const BOOKING_STATUS_LABELS: Record<BookingStatus, string> = {
  PENDING_CONFIRMATION: 'En attente',
  CONFIRMED: 'Confirmée',
  CANCELLED: 'Annulée',
  COMPLETED: 'Terminée'
};

const PROPOSAL_STATUS_LABELS: Record<ProposalStatus, string> = {
  PENDING: 'En attente',
  ACCEPTED: 'Acceptée',
  REJECTED: 'Refusée',
  EXPIRED: 'Expirée',
  WITHDRAWN: 'Retirée'
};

const VERIFICATION_LABELS: Record<VerificationStatus, string> = {
  VERIFIED: 'Vérifié',
  PENDING: 'En attente',
  REJECTED: 'Rejeté'
};

const MODERATION_LABELS: Record<ModerationStatus, string> = {
  PUBLISHED: 'Publié',
  FLAGGED: 'Signalé',
  HIDDEN: 'Masqué'
};

const PRICE_TYPE_LABELS: Record<PriceType, string> = {
  FIXED: 'Forfait fixe',
  PER_GUEST: 'Par invité',
  STARTING_FROM: 'À partir de',
  INDICATIVE: 'Fourchette indicative',
  ON_QUOTE: 'Sur devis'
};

/** Retourne la date locale courante au format ISO YYYY-MM-DD. */
export function todayIso(): string {
  return toLocalIsoDate(new Date());
}

/** Retourne une date locale décalée de N jours au format ISO YYYY-MM-DD. */
export function daysFromTodayIso(days: number): string {
  const target = new Date();
  target.setDate(target.getDate() + days);
  return toLocalIsoDate(target);
}

/** Convertit une date JS en chaîne locale YYYY-MM-DD sans décalage UTC. */
export function toLocalIsoDate(date: Date): string {
  const offsetMs = date.getTimezoneOffset() * 60000;
  return new Date(date.getTime() - offsetMs).toISOString().slice(0, 10);
}

/** Formate une date ISO (YYYY-MM-DD) en français lisible (ex: 12 janvier 2027). */
export function formatLongDate(iso: string | null | undefined): string {
  if (!iso) return '';
  const [year, month, day] = iso.split('-').map(Number);
  if (!year || !month || !day) return iso;
  return LONG_DATE_FORMATTER.format(new Date(year, month - 1, day));
}

/** Salutation simple adaptée à l'heure de la journée. */
export function timeGreeting(date: Date = new Date()): string {
  const hour = date.getHours();
  if (hour >= 5 && hour < 12) return 'Bonjour';
  if (hour >= 12 && hour < 18) return 'Bon après-midi';
  return 'Bonsoir';
}

/** Formate un montant numérique en style français sans décimales. */
export function formatAmount(value: number | string | null | undefined): string {
  return AMOUNT_FORMATTER.format(Number(value ?? 0));
}

/** Extrait 1 à 2 initiales en majuscules à partir d'un nom ou d'une enseigne. */
export function getInitials(name: string | null | undefined, fallback = '?'): string {
  const parts = (name ?? '').trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return fallback;
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[1][0]}`.toUpperCase();
}

/** Résout l'image de couverture correspondant au slug d'une catégorie. */
export function categoryImage(slug: string): string {
  return CATEGORY_PHOTOS.has(slug) ? `/images/${slug}.jpg` : '/images/hero-fes.jpg';
}

export function formatRoleLabel(role: UserRole | null | undefined): string {
  return role ? (ROLE_LABELS[role] ?? 'Organisateur') : 'Organisateur';
}

export function formatEventStatus(status: EventStatus): string {
  return EVENT_STATUS_LABELS[status] ?? status;
}

export function formatEventServiceStatus(status: EventServiceStatus): string {
  return EVENT_SERVICE_STATUS_LABELS[status] ?? status;
}

export function formatBookingStatus(status: BookingStatus): string {
  return BOOKING_STATUS_LABELS[status] ?? status;
}

export function formatProposalStatus(status: ProposalStatus): string {
  return PROPOSAL_STATUS_LABELS[status] ?? status;
}

export function formatQuoteRequestStatus(
  status: QuoteRequestStatus,
  perspective: 'organizer' | 'pro' = 'organizer'
): string {
  const labels: Record<QuoteRequestStatus, string> = {
    SENT: perspective === 'pro' ? 'Reçue' : 'Envoyée',
    QUOTED: 'Devis envoyé',
    DECLINED: 'Refusée',
    CANCELLED: 'Annulée',
    EXPIRED: 'Expirée'
  };
  return labels[status] ?? status;
}

export function formatVerificationStatus(status: VerificationStatus): string {
  return VERIFICATION_LABELS[status] ?? status;
}

export function formatModerationStatus(status: ModerationStatus): string {
  return MODERATION_LABELS[status] ?? status;
}

export function formatPriceType(type: PriceType): string {
  return PRICE_TYPE_LABELS[type] ?? type;
}
