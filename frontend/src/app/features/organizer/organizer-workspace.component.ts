import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EventItem } from '../../core/models/event.models';
import { ProfessionalCard } from '../../core/models/professional.models';
import { Category, City, EventType } from '../../core/models/referential.models';
import { AuthService } from '../../core/services/auth.service';
import { EventService } from '../../core/services/event.service';
import { FavoriteService } from '../../core/services/favorite.service';
import { ReferentialService } from '../../core/services/referential.service';
import { ToastService } from '../../core/services/toast.service';
import { extractApiError } from '../../core/utils/api-error.util';
import { formatEventStatus, timeGreeting, todayIso } from '../../core/utils/formatters';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';
import { ProCardComponent } from '../../shared/components/pro-card.component';

type OrgTab = 'events' | 'create' | 'favorites';

@Component({
  selector: 'app-organizer-workspace',
  imports: [ReactiveFormsModule, RouterLink, DatePipe, DecimalPipe, EmptyStateComponent, ProCardComponent],
  templateUrl: './organizer-workspace.component.html',
  styleUrl: './organizer-workspace.component.css'
})
export class OrganizerWorkspaceComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly referentialService = inject(ReferentialService);
  private readonly eventService = inject(EventService);
  private readonly favoriteService = inject(FavoriteService);
  private readonly toast = inject(ToastService);
  protected readonly auth = inject(AuthService);

  protected readonly activeTab = signal<OrgTab>('events');
  protected readonly step = signal(1);
  protected readonly cities = signal<City[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly eventTypes = signal<EventType[]>([]);
  protected readonly events = signal<EventItem[]>([]);
  protected readonly favorites = signal<ProfessionalCard[]>([]);
  protected readonly selectedCategories = signal<Set<number>>(new Set());
  protected readonly editingEventId = signal<number | null>(null);
  protected readonly confirmDeleteId = signal<number | null>(null);
  protected readonly submitting = signal(false);
  protected readonly loadingEvents = signal(true);

  protected readonly today = todayIso();
  protected readonly greeting = timeGreeting();
  readonly formatEventStatus = formatEventStatus;

  protected readonly eventForm = this.fb.nonNullable.group({
    title: ['', [Validators.required]],
    eventTypeId: ['', [Validators.required]],
    cityId: ['', [Validators.required]],
    eventDate: ['', [Validators.required]],
    guestCount: [100, [Validators.required, Validators.min(1)]],
    totalBudget: [20000, [Validators.required, Validators.min(0)]],
    description: ['']
  });

  protected readonly featuredEvent = computed<EventItem | null>(() => {
    const all = this.events();
    if (all.length === 0) return null;
    const upcoming = all.find(
      (e) => (e.status === 'PLANNING' || e.status === 'CONFIRMED') && this.daysUntil(e.eventDate) >= 0
    );
    return upcoming ?? all.find((e) => e.status === 'PLANNING' || e.status === 'CONFIRMED') ?? all[0];
  });

  protected readonly otherEvents = computed<EventItem[]>(() => {
    const main = this.featuredEvent();
    return main ? this.events().filter((e) => e.id !== main.id) : [];
  });

  protected readonly humanSubtitle = computed(() => {
    const main = this.featuredEvent();
    if (!main) return 'Créez votre premier événement pour organiser vos prestations et suivre votre budget.';

    const proposalsWaiting = main.services.filter((s) => s.status === 'PROPOSAL_RECEIVED');
    if (proposalsWaiting.length > 0) {
      return `Un devis vous attend pour ${proposalsWaiting.map((s) => s.categoryName).join(' et ')}.`;
    }

    const remaining = main.services.filter((s) => s.status !== 'CONFIRMED');
    if (remaining.length === 0) {
      return `Toutes les prestations de ${main.title} sont confirmées.`;
    }
    return `Il vous reste ${remaining.length} prestation(s) à finaliser pour ${main.title}.`;
  });

  protected readonly selectedCategoryNames = computed(() => {
    const ids = this.selectedCategories();
    return this.categories().filter((c) => ids.has(c.id)).map((c) => c.name);
  });

  ngOnInit(): void {
    this.referentialService.getCities().subscribe({ next: (d) => this.cities.set(d), error: () => {} });
    this.referentialService.getCategories().subscribe({ next: (d) => this.categories.set(d), error: () => {} });
    this.referentialService.getEventTypes().subscribe({ next: (d) => this.eventTypes.set(d), error: () => {} });
    this.loadEvents();
    this.loadFavorites();
  }

  selectedEventTypeName(): string {
    const id = Number(this.eventForm.controls.eventTypeId.value);
    return this.eventTypes().find((t) => t.id === id)?.name ?? '-';
  }

  selectedCityName(): string {
    const id = Number(this.eventForm.controls.cityId.value);
    return this.cities().find((c) => c.id === id)?.name ?? '-';
  }

  confirmedServicesCount(ev: EventItem): number {
    return ev.services.filter((s) => s.status === 'CONFIRMED').length;
  }

  progressPercent(ev: EventItem): number {
    if (ev.services.length === 0) return 0;
    return Math.round((this.confirmedServicesCount(ev) / ev.services.length) * 100);
  }

  nextStepMessage(ev: EventItem): string {
    const proposalSrv = ev.services.find((s) => s.status === 'PROPOSAL_RECEIVED');
    if (proposalSrv) {
      return `Prochaine action : comparer le devis reçu pour ${proposalSrv.categoryName}.`;
    }
    const toSearch = ev.services.filter((s) => s.status === 'TO_SEARCH').map((s) => s.categoryName);
    if (toSearch.length > 0) {
      return `Il vous reste à trouver : ${toSearch.join(', ')}.`;
    }
    const pending = ev.services.filter((s) => s.status !== 'CONFIRMED').map((s) => s.categoryName);
    if (pending.length > 0) {
      return `En attente de réponse pour : ${pending.join(', ')}.`;
    }
    return 'Toutes vos prestations sont confirmées. Vous êtes prêt pour le jour J.';
  }

  formatCountdownBadge(iso: string): string {
    const diff = this.daysUntil(iso);
    if (diff === 0) return 'Jour J';
    if (diff > 0) return `J-${diff}`;
    return 'Passé';
  }

  formatCountdownSub(iso: string): string {
    const diff = this.daysUntil(iso);
    if (diff === 0) return "C'est aujourd'hui";
    if (diff === 1) return 'Demain';
    if (diff > 1) return 'jours restants';
    return 'Événement passé';
  }

  openCreateTab(): void {
    if (this.activeTab() === 'create' && this.editingEventId()) {
      return;
    }
    this.startCreate();
  }

  startCreate(): void {
    this.editingEventId.set(null);
    this.step.set(1);
    this.selectedCategories.set(new Set());
    this.eventForm.reset({
      title: '',
      eventTypeId: '',
      cityId: '',
      eventDate: '',
      guestCount: 100,
      totalBudget: 20000,
      description: ''
    });
    this.activeTab.set('create');
  }

  editEvent(ev: EventItem): void {
    this.editingEventId.set(ev.id);
    this.step.set(1);
    this.eventForm.patchValue({
      title: ev.title,
      eventTypeId: String(ev.eventTypeId),
      cityId: String(ev.cityId),
      eventDate: ev.eventDate,
      guestCount: ev.guestCount,
      totalBudget: ev.totalBudget,
      description: ev.description ?? ''
    });
    this.selectedCategories.set(new Set(ev.services.map((s) => s.categoryId)));
    this.activeTab.set('create');
  }

  toggleCategory(categoryId: number): void {
    const next = new Set(this.selectedCategories());
    if (next.has(categoryId)) {
      next.delete(categoryId);
    } else {
      next.add(categoryId);
    }
    this.selectedCategories.set(next);
  }

  nextStep(): void {
    if (this.step() === 1) {
      const c = this.eventForm.controls;
      if (c.title.invalid || c.eventTypeId.invalid || c.cityId.invalid || c.eventDate.invalid) {
        c.title.markAsTouched();
        c.eventTypeId.markAsTouched();
        c.cityId.markAsTouched();
        c.eventDate.markAsTouched();
        this.toast.error('Veuillez renseigner le nom, le type, la ville et la date.');
        return;
      }
      if (c.eventDate.value < this.today) {
        this.toast.error("La date de l'événement ne peut pas être dans le passé.");
        return;
      }
    }
    if (this.step() === 2) {
      const c = this.eventForm.controls;
      if (c.guestCount.invalid || c.totalBudget.invalid) {
        c.guestCount.markAsTouched();
        c.totalBudget.markAsTouched();
        this.toast.error("Indiquez un nombre d'invités (>= 1) et un budget valide.");
        return;
      }
    }
    if (this.step() === 3 && this.selectedCategories().size === 0) {
      this.toast.error('Sélectionnez au moins une catégorie de service.');
      return;
    }
    this.step.set(this.step() + 1);
  }

  submitEvent(): void {
    if (this.eventForm.invalid || this.selectedCategories().size === 0) {
      this.toast.error('Veuillez vérifier les informations saisies.');
      return;
    }
    const raw = this.eventForm.getRawValue();
    const payload = {
      title: raw.title,
      eventTypeId: Number(raw.eventTypeId),
      cityId: Number(raw.cityId),
      eventDate: raw.eventDate,
      guestCount: Number(raw.guestCount),
      totalBudget: Number(raw.totalBudget),
      description: raw.description,
      services: Array.from(this.selectedCategories()).map((categoryId) => ({ categoryId }))
    };

    this.submitting.set(true);
    const editId = this.editingEventId();
    const request$ = editId ? this.eventService.updateEvent(editId, payload) : this.eventService.createEvent(payload);

    request$.subscribe({
      next: () => {
        this.submitting.set(false);
        this.editingEventId.set(null);
        this.loadEvents();
        this.activeTab.set('events');
        this.toast.success(editId ? 'Événement mis à jour.' : 'Événement créé avec succès.');
      },
      error: (err) => {
        this.submitting.set(false);
        this.toast.error(extractApiError(err, "Impossible d'enregistrer cet événement."));
      }
    });
  }

  deleteEvent(id: number): void {
    this.eventService.deleteEvent(id).subscribe({
      next: () => {
        this.confirmDeleteId.set(null);
        this.loadEvents();
        this.toast.info('Événement supprimé.');
      },
      error: (err) => this.toast.error(extractApiError(err, 'Suppression impossible.'))
    });
  }

  removeFavorite(proId: number): void {
    this.favoriteService.remove(proId).subscribe({
      next: () => {
        this.loadFavorites();
        this.toast.info('Retiré des favoris.');
      },
      error: () => this.toast.error('Impossible de retirer ce favori pour le moment.')
    });
  }

  private daysUntil(iso: string): number {
    const [year, month, day] = iso.split('-').map(Number);
    if (!year || !month || !day) return 0;
    const target = new Date(year, month - 1, day);
    const today = new Date();
    today.setHours(0, 0, 0, 0);
    return Math.round((target.getTime() - today.getTime()) / 86400000);
  }

  private loadEvents(): void {
    this.loadingEvents.set(true);
    this.eventService.listMyEvents().subscribe({
      next: (data) => {
        this.events.set(data);
        this.loadingEvents.set(false);
      },
      error: () => {
        this.loadingEvents.set(false);
        this.toast.error('Impossible de charger vos événements.');
      }
    });
  }

  private loadFavorites(): void {
    this.favoriteService.list().subscribe({ next: (data) => this.favorites.set(data), error: () => {} });
  }
}
