import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ProfessionalService } from '../../../core/services/professional.service';
import { FavoriteService } from '../../../core/services/favorite.service';
import { EventService } from '../../../core/services/event.service';
import { PlannerService } from '../../../core/services/planner.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import {
  Availability,
  AvailabilityStatus,
  PriceType,
  ProfessionalCard,
  ProfessionalDetail,
  ServiceOffering
} from '../../../core/models/professional.models';
import { EventItem } from '../../../core/models/event.models';
import { IconComponent } from '../../../shared/components/icon.component';
import { LightboxPhoto, PhotoLightboxComponent } from '../../../shared/components/photo-lightbox.component';
import { ProCardComponent } from '../../../shared/components/pro-card.component';
import { extractApiError } from '../../../core/utils/api-error.util';
import { formatAmount, formatLongDate, formatPriceType, getInitials, todayIso } from '../../../core/utils/formatters';

interface CalendarCell {
  iso: string;
  day: number;
  isPast: boolean;
  isToday: boolean;
  unavailableStatus: AvailabilityStatus | null;
}

interface RatingBar {
  stars: number;
  count: number;
  percent: number;
}

@Component({
  selector: 'app-professional-detail',
  imports: [RouterLink, DatePipe, DecimalPipe, FormsModule, IconComponent, PhotoLightboxComponent, ProCardComponent],
  templateUrl: './professional-detail.component.html',
  styleUrl: './professional-detail.component.css'
})
export class ProfessionalDetailComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly proService = inject(ProfessionalService);
  private readonly favoriteService = inject(FavoriteService);
  private readonly eventService = inject(EventService);
  private readonly plannerService = inject(PlannerService);
  private readonly toast = inject(ToastService);
  protected readonly auth = inject(AuthService);

  protected readonly pro = signal<ProfessionalDetail | null>(null);
  protected readonly relatedPros = signal<ProfessionalCard[]>([]);
  protected readonly myEvents = signal<EventItem[]>([]);
  protected readonly selectedEventId = signal<string>('');
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly isFavorite = signal(false);
  protected readonly linkCopied = signal(false);
  protected readonly submittingQuote = signal(false);
  protected readonly lightboxIndex = signal<number | null>(null);
  protected readonly calendarBase = signal(new Date(new Date().getFullYear(), new Date().getMonth(), 1));
  protected readonly selectedCalendarDate = signal<string | null>(null);
  protected readonly selectedOfferId = signal<string>('');
  protected readonly estimatorGuests = signal(150);
  protected readonly estimatorCityId = signal<number>(0);

  protected selectedEventServiceId = '';
  protected budgetHint: number | null = null;
  protected quoteMessage = '';

  protected readonly weekdays = ['Lu', 'Ma', 'Me', 'Je', 'Ve', 'Sa', 'Di'] as const;
  protected readonly starScale = [1, 2, 3, 4, 5] as const;

  protected readonly formatAmount = formatAmount;
  protected readonly formatLongDate = formatLongDate;
  protected readonly formatPriceType = formatPriceType;

  private readonly todayDate = new Date();
  private readonly todayIsoStr = todayIso();

  protected readonly orderedServices = computed<ServiceOffering[]>(() =>
    [...(this.pro()?.services ?? [])].sort((a, b) => a.id - b.id)
  );

  protected readonly includedItemsByService = computed<Map<number, string[]>>(() => {
    const map = new Map<number, string[]>();
    for (const service of this.orderedServices()) {
      map.set(service.id, parseIncludedItems(service.description));
    }
    return map;
  });

  protected readonly primaryCategory = computed(() => this.orderedServices()[0]?.categoryName ?? '');
  protected readonly primaryCategoryId = computed(() => this.orderedServices()[0]?.categoryId ?? null);

  protected readonly galleryPhotos = computed<LightboxPhoto[]>(() => {
    const seen = new Set<string>();
    const photos: LightboxPhoto[] = [];
    for (const service of this.orderedServices()) {
      for (const img of service.images ?? []) {
        const resolved = this.proService.resolveImageUrl(img.imageUrl);
        if (resolved && !seen.has(resolved)) {
          seen.add(resolved);
          photos.push({ url: resolved, caption: service.title });
        }
      }
    }
    return photos;
  });

  protected readonly selectedOffer = computed<ServiceOffering | null>(() => {
    const id = Number(this.selectedOfferId());
    if (!id) return null;
    return this.pro()?.services.find((s) => s.id === id) ?? null;
  });

  protected readonly activePriceLabel = computed(() => {
    const picked = this.selectedOffer();
    if (picked) {
      const main = this.formatPriceMain(picked.priceType, picked.minPrice, picked.maxPrice);
      return picked.priceType === 'PER_GUEST' ? `${main} / invité` : main;
    }

    const priced = (this.pro()?.services ?? [])
      .filter((s) => s.minPrice != null)
      .sort((a, b) => Number(a.minPrice) - Number(b.minPrice));
    if (priced.length === 0) return 'Sur devis';

    const lowest = priced[0];
    const amount = formatAmount(Number(lowest.minPrice));
    return lowest.priceType === 'PER_GUEST' ? `${amount} DH / invité` : `À partir de ${amount} DH`;
  });

  protected readonly estimatorTargetOffer = computed<ServiceOffering | null>(() => {
    const picked = this.selectedOffer();
    if (picked && picked.minPrice != null && picked.priceType !== 'ON_QUOTE') return picked;
    return this.orderedServices().find((s) => s.minPrice != null && s.priceType !== 'ON_QUOTE') ?? null;
  });

  protected readonly estimatorTravelFee = computed<number>(() => {
    const p = this.pro();
    const cityId = this.estimatorCityId();
    if (!p || !cityId || cityId === p.primaryCityId) return 0;
    const area = p.areas.find((a) => a.cityId === cityId);
    return area?.travelFee ? Number(area.travelFee) : 0;
  });

  protected readonly estimatorTotalMin = computed<number>(() => {
    const offer = this.estimatorTargetOffer();
    if (!offer || offer.minPrice == null) return 0;
    const base =
      offer.priceType === 'PER_GUEST'
        ? Number(offer.minPrice) * this.estimatorGuests()
        : Number(offer.minPrice);
    return Math.round(base + this.estimatorTravelFee());
  });

  protected readonly estimatorTotalLabel = computed<string>(() => {
    const offer = this.estimatorTargetOffer();
    if (!offer || offer.minPrice == null) return 'Sur devis';

    const minTotal = this.estimatorTotalMin();
    const hasRange = offer.maxPrice != null && offer.priceType !== 'FIXED';
    if (hasRange) {
      const maxBase =
        offer.priceType === 'PER_GUEST'
          ? Number(offer.maxPrice) * this.estimatorGuests()
          : Number(offer.maxPrice);
      const maxTotal = Math.round(maxBase + this.estimatorTravelFee());
      return `${formatAmount(minTotal)} - ${formatAmount(maxTotal)} DH`;
    }
    return `${formatAmount(minTotal)} DH`;
  });

  protected readonly roundedRating = computed(() => Math.round(Number(this.pro()?.averageRating ?? 0)));

  protected readonly ratingDistribution = computed<RatingBar[]>(() => {
    const reviews = this.pro()?.reviews ?? [];
    const total = reviews.length;
    return [5, 4, 3, 2, 1].map((stars) => {
      const count = reviews.filter((r) => r.rating === stars).length;
      return { stars, count, percent: total > 0 ? Math.round((count / total) * 100) : 0 };
    });
  });

  protected readonly selectedEventServices = computed(() => {
    const id = Number(this.selectedEventId());
    return this.myEvents().find((e) => e.id === id)?.services ?? [];
  });

  protected readonly selectedEventDateConflict = computed<AvailabilityStatus | null>(() => {
    const id = Number(this.selectedEventId());
    const ev = this.myEvents().find((e) => e.id === id);
    if (!ev) return null;
    const hit = (this.pro()?.upcomingUnavailableDates ?? []).find((u) => u.unavailableDate === ev.eventDate);
    return hit?.status ?? null;
  });

  protected readonly isCurrentMonth = computed(() => {
    const base = this.calendarBase();
    return base.getFullYear() === this.todayDate.getFullYear() && base.getMonth() === this.todayDate.getMonth();
  });

  protected readonly calendarLeadingPads = computed(() => {
    const firstWeekday = this.calendarBase().getDay();
    const mondayOffset = (firstWeekday + 6) % 7;
    return Array.from({ length: mondayOffset }, (_, i) => i);
  });

  protected readonly calendarDays = computed<CalendarCell[]>(() =>
    buildCalendarCells(this.calendarBase(), this.todayIsoStr, this.pro()?.upcomingUnavailableDates ?? [])
  );

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      const id = Number(params.get('id'));
      if (id) {
        this.loadProfile(id);
      }
    });
  }

  includedItemsFor(serviceId: number): string[] {
    return this.includedItemsByService().get(serviceId) ?? [];
  }

  scrollToSection(id: string): void {
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }

  formatLocation(city: string, address?: string | null): string {
    const cleanAddr = address?.trim();
    if (!cleanAddr) return city;
    if (normalizeText(cleanAddr).includes(normalizeText(city))) {
      return cleanAddr;
    }
    return `${cleanAddr}, ${city}`;
  }

  formatPhone(phone: string): string {
    const digits = phone.replace(/\D/g, '');
    if (digits.length !== 10) return phone;
    return `${digits.slice(0, 2)} ${digits.slice(2, 4)} ${digits.slice(4, 6)} ${digits.slice(6, 8)} ${digits.slice(8, 10)}`;
  }

  shiftMonth(delta: number): void {
    const base = this.calendarBase();
    this.calendarBase.set(new Date(base.getFullYear(), base.getMonth() + delta, 1));
  }

  resetToCurrentMonth(): void {
    this.calendarBase.set(new Date(this.todayDate.getFullYear(), this.todayDate.getMonth(), 1));
  }

  selectCalendarDay(iso: string): void {
    this.selectedCalendarDate.set(this.selectedCalendarDate() === iso ? null : iso);
  }

  cellTooltip(cell: CalendarCell): string | null {
    if (cell.unavailableStatus === 'BOOKED') return 'Date déjà réservée';
    if (cell.unavailableStatus === 'BLOCKED_MANUAL') return 'Date bloquée par le prestataire';
    return null;
  }

  useSelectedDateForQuote(): void {
    const picked = this.selectedCalendarDate();
    if (!picked) return;
    if (!this.quoteMessage.trim()) {
      this.quoteMessage = `Bonjour, je souhaite vérifier votre disponibilité pour le ${this.formatIsoDate(picked)}.`;
    }
    this.scrollToSection('quote-panel');
  }

  formatIsoDate(iso: string): string {
    const [y, m, d] = iso.split('-');
    return d && m && y ? `${d}/${m}/${y}` : iso;
  }

  initialsOf(name: string): string {
    return getInitials(name, 'U');
  }

  instagramUrl(handle: string): string {
    const clean = handle.replace(/^@/, '').trim();
    return `https://instagram.com/${encodeURIComponent(clean)}`;
  }

  openLightbox(index: number): void {
    this.lightboxIndex.set(index);
  }

  openLightboxByUrl(url: string): void {
    const idx = this.galleryPhotos().findIndex((p) => p.url === url);
    this.lightboxIndex.set(idx >= 0 ? idx : 0);
  }

  pickServiceForQuote(service: ServiceOffering): void {
    const id = String(service.id);
    if (this.selectedOfferId() === id) {
      this.selectedOfferId.set('');
      return;
    }
    this.selectedOfferId.set(id);
    if (service.minPrice != null && service.priceType !== 'PER_GUEST') {
      this.budgetHint = Number(service.minPrice);
    }
    if (window.innerWidth <= 960) {
      this.scrollToSection('quote-panel');
    }
  }

  onSelectOfferDropdown(id: string): void {
    this.selectedOfferId.set(id);
  }

  clearQuoteSelection(): void {
    this.selectedOfferId.set('');
    this.selectedCalendarDate.set(null);
  }

  copyShareLink(): void {
    navigator.clipboard?.writeText(window.location.href).then(
      () => {
        this.linkCopied.set(true);
        this.toast.success('Lien de la fiche copié.');
        setTimeout(() => this.linkCopied.set(false), 2200);
      },
      () => this.toast.info(window.location.href)
    );
  }

  onSelectEvent(eventId: string): void {
    this.selectedEventId.set(eventId);
    const ev = this.myEvents().find((e) => String(e.id) === eventId);
    if (ev) {
      if (ev.guestCount > 0) {
        this.estimatorGuests.set(Math.min(500, Math.max(30, ev.guestCount)));
      }
      const p = this.pro();
      if (p && (ev.cityId === p.primaryCityId || p.areas.some((a) => a.cityId === ev.cityId))) {
        this.estimatorCityId.set(ev.cityId);
      }
    }

    const proCategoryIds = new Set((this.pro()?.services ?? []).map((s) => s.categoryId));
    const matched = this.selectedEventServices().find((srv) => proCategoryIds.has(srv.categoryId));
    this.selectedEventServiceId = matched ? String(matched.id) : '';
  }

  onEstimatorGuestsInput(event: Event): void {
    this.estimatorGuests.set(Number((event.target as HTMLInputElement).value));
  }

  applyEstimateToQuote(): void {
    const offer = this.estimatorTargetOffer();
    if (!offer) return;
    this.selectedOfferId.set(String(offer.id));
    this.budgetHint = this.estimatorTotalMin();
    this.toast.info(`Estimation de ${formatAmount(this.budgetHint)} DH appliquée au devis.`);
    if (window.innerWidth <= 960) {
      this.scrollToSection('quote-panel');
    }
  }

  sendQuoteRequest(): void {
    const currentPro = this.pro();
    const eventId = Number(this.selectedEventId());
    const eventServiceId = Number(this.selectedEventServiceId);
    if (!currentPro || !eventId || !eventServiceId) {
      this.toast.error('Sélectionnez un événement et un besoin concerné.');
      return;
    }

    this.submittingQuote.set(true);
    this.plannerService.sendQuoteRequest(eventId, {
      eventServiceId,
      professionalId: currentPro.id,
      serviceId: this.selectedOfferId() ? Number(this.selectedOfferId()) : null,
      budgetHint: this.budgetHint,
      message: this.quoteMessage
    }).subscribe({
      next: () => {
        this.submittingQuote.set(false);
        this.toast.success('Demande de devis envoyée avec succès.');
        this.quoteMessage = '';
        this.budgetHint = null;
      },
      error: (err) => {
        this.submittingQuote.set(false);
        this.toast.error(extractApiError(err, "Erreur lors de l'envoi de la demande."));
      }
    });
  }

  toggleFavorite(): void {
    const current = this.pro();
    if (!current) return;
    if (this.isFavorite()) {
      this.favoriteService.remove(current.id).subscribe({
        next: () => {
          this.isFavorite.set(false);
          this.toast.info('Retiré de vos favoris.');
        },
        error: (err) => this.toast.error(extractApiError(err, 'Impossible de retirer ce favori.'))
      });
    } else {
      this.favoriteService.add(current.id).subscribe({
        next: () => {
          this.isFavorite.set(true);
          this.toast.success('Ajouté à vos favoris.');
        },
        error: (err) => this.toast.error(extractApiError(err, "Impossible d'ajouter ce favori."))
      });
    }
  }

  resolveImg(url: string): string {
    return this.proService.resolveImageUrl(url) ?? '';
  }

  formatPriceMain(type: PriceType, min?: number | null, max?: number | null): string {
    if (type === 'ON_QUOTE' || min === null || min === undefined) return 'Sur devis';
    const minStr = formatAmount(min);
    if (max && type !== 'FIXED') {
      return `${minStr} - ${formatAmount(max)} DH`;
    }
    return `${minStr} DH`;
  }

  private loadProfile(id: number): void {
    this.loading.set(true);
    this.error.set(null);
    this.lightboxIndex.set(null);
    this.selectedCalendarDate.set(null);
    this.selectedOfferId.set('');
    this.relatedPros.set([]);
    this.resetToCurrentMonth();

    this.proService.getPublicDetail(id).subscribe({
      next: (data) => {
        this.pro.set(data);
        this.estimatorCityId.set(data.primaryCityId);
        this.loading.set(false);
        this.loadRelatedAndOrganizerContext(data);
      },
      error: (err) => {
        this.error.set(extractApiError(err, 'Prestataire introuvable.'));
        this.loading.set(false);
      }
    });
  }

  private loadRelatedAndOrganizerContext(data: ProfessionalDetail): void {
    this.proService.search({ cityId: data.primaryCityId, sortBy: 'score' }).subscribe({
      next: (list) => this.relatedPros.set(list.filter((item) => item.id !== data.id).slice(0, 3)),
      error: () => {}
    });

    if (this.auth.userRole() !== 'ORGANIZER') return;

    this.favoriteService.list().subscribe({
      next: (favs) => this.isFavorite.set(favs.some((f) => f.id === data.id)),
      error: () => {}
    });
    this.eventService.listMyEvents().subscribe({
      next: (events) => this.myEvents.set(events),
      error: () => {}
    });
  }
}

function normalizeText(value: string): string {
  return value.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
}

/** Découpe une courte description en liste de points inclus (3 à 8 éléments). */
function parseIncludedItems(desc?: string | null): string[] {
  if (!desc || desc.length > 240) return [];
  const rawParts = desc
    .trim()
    .replace(/\.$/, '')
    .split(', ')
    .map((part) => part.trim())
    .filter((part) => part.length >= 3);

  const items: string[] = [];
  for (let i = 0; i < rawParts.length; i++) {
    const segment = rawParts[i];
    const isLast = i === rawParts.length - 1;
    if (isLast && segment.toLowerCase().includes(' et ')) {
      const pair = segment.split(/\s+et\s+/i).map((s) => s.trim());
      if (pair.length === 2 && pair[0].includes(' ') && pair[1].includes(' ')) {
        items.push(pair[0], pair[1]);
        continue;
      }
    }
    items.push(segment);
  }

  const valid = items.filter((s) => s.length >= 3 && s.length <= 68);
  if (valid.length < 3 || valid.length > 8) return [];
  return valid.map((item) => item.charAt(0).toUpperCase() + item.slice(1));
}

/** Construit les cases journalières d'un mois pour le calendrier de disponibilité. */
function buildCalendarCells(
  base: Date,
  todayIsoStr: string,
  unavailableDates: Availability[]
): CalendarCell[] {
  const year = base.getFullYear();
  const month = base.getMonth();
  const daysInMonth = new Date(year, month + 1, 0).getDate();

  const statusByDate = new Map<string, AvailabilityStatus>();
  for (const item of unavailableDates) {
    statusByDate.set(item.unavailableDate, item.status);
  }

  const cells: CalendarCell[] = [];
  for (let day = 1; day <= daysInMonth; day++) {
    const iso = `${year}-${String(month + 1).padStart(2, '0')}-${String(day).padStart(2, '0')}`;
    cells.push({
      iso,
      day,
      isPast: iso < todayIsoStr,
      isToday: iso === todayIsoStr,
      unavailableStatus: statusByDate.get(iso) ?? null
    });
  }
  return cells;
}
