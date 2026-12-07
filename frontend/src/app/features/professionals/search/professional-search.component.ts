import { DecimalPipe, NgTemplateOutlet } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Subscription, debounceTime } from 'rxjs';
import { ReferentialService } from '../../../core/services/referential.service';
import { ProfessionalService } from '../../../core/services/professional.service';
import { FavoriteService } from '../../../core/services/favorite.service';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { Category, City } from '../../../core/models/referential.models';
import { ProfessionalCard } from '../../../core/models/professional.models';
import { EmptyStateComponent } from '../../../shared/components/empty-state.component';
import { IconComponent } from '../../../shared/components/icon.component';
import { ProCardComponent } from '../../../shared/components/pro-card.component';
import { extractApiError } from '../../../core/utils/api-error.util';
import { categoryImage, formatAmount, formatLongDate, getInitials, todayIso } from '../../../core/utils/formatters';

type SortOption = 'score' | 'rating' | 'price_asc' | 'price_desc';

interface ActiveFilterChip {
  key: 'query' | 'cityId' | 'categoryId' | 'maxBudget' | 'eventDate' | 'minRating';
  label: string;
}

interface SearchFiltersValue {
  query: string;
  cityId: string;
  categoryId: string;
  maxBudget: string;
  eventDate: string;
  minRating: string;
  sortBy: SortOption;
}

@Component({
  selector: 'app-professional-search',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    DecimalPipe,
    NgTemplateOutlet,
    EmptyStateComponent,
    IconComponent,
    ProCardComponent
  ],
  host: {
    '(window:scroll)': 'onWindowScroll()'
  },
  templateUrl: './professional-search.component.html',
  styleUrl: './professional-search.component.css'
})
export class ProfessionalSearchComponent implements OnInit, OnDestroy {
  private readonly fb = inject(FormBuilder);
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly referentialService = inject(ReferentialService);
  private readonly proService = inject(ProfessionalService);
  private readonly favoriteService = inject(FavoriteService);
  private readonly toast = inject(ToastService);
  protected readonly auth = inject(AuthService);

  private readonly subscriptions = new Subscription();
  private searchSub?: Subscription;
  private initialized = false;

  protected readonly cities = signal<City[]>([]);
  protected readonly categories = signal<Category[]>([]);
  protected readonly professionals = signal<ProfessionalCard[]>([]);
  protected readonly favoriteIds = signal<Set<number>>(new Set());
  protected readonly loading = signal(true);
  protected readonly viewMode = signal<'editorial' | 'list'>('editorial');
  protected readonly mobileFiltersOpen = signal(false);
  protected readonly showMobileFab = signal(false);

  protected readonly today = todayIso();
  protected readonly categoryImage = categoryImage;
  protected readonly formatAmount = formatAmount;
  protected readonly formatLongDate = formatLongDate;
  protected readonly getInitials = getInitials;

  protected readonly budgetPresets = [10000, 25000, 50000] as const;
  protected readonly sortOptions: { value: SortOption; label: string }[] = [
    { value: 'score', label: 'Pertinence' },
    { value: 'rating', label: 'Mieux notés' },
    { value: 'price_asc', label: 'Prix croissant' },
    { value: 'price_desc', label: 'Prix décroissant' }
  ];

  protected readonly filtersForm = this.fb.nonNullable.group({
    query: [''],
    cityId: [''],
    categoryId: [''],
    maxBudget: [''],
    eventDate: [''],
    minRating: [''],
    sortBy: ['score' as SortOption]
  });

  protected readonly filterSnapshot = signal<SearchFiltersValue>(this.filtersForm.getRawValue());

  protected readonly activeCategoryHeading = computed(() => {
    const f = this.filterSnapshot();
    const cat = this.categories().find((c) => String(c.id) === f.categoryId);
    const city = this.cities().find((c) => String(c.id) === f.cityId);
    if (cat && city) return `${cat.name} à ${city.name}`;
    if (cat) return cat.name;
    if (city) return `Prestataires à ${city.name}`;
    return 'Tous les prestataires';
  });

  protected readonly activeChips = computed<ActiveFilterChip[]>(() => {
    const f = this.filterSnapshot();
    const chips: ActiveFilterChip[] = [];

    if (f.query.trim()) {
      chips.push({ key: 'query', label: `"${f.query.trim()}"` });
    }
    if (f.cityId) {
      const cityName = this.cities().find((c) => String(c.id) === f.cityId)?.name;
      if (cityName) chips.push({ key: 'cityId', label: cityName });
    }
    if (f.categoryId) {
      const catName = this.categories().find((c) => String(c.id) === f.categoryId)?.name;
      if (catName) chips.push({ key: 'categoryId', label: catName });
    }
    if (f.maxBudget) {
      chips.push({ key: 'maxBudget', label: `Max ${formatAmount(f.maxBudget)} DH` });
    }
    if (f.eventDate) {
      const [y, m, d] = f.eventDate.split('-');
      chips.push({ key: 'eventDate', label: d && m && y ? `Le ${d}/${m}/${y}` : f.eventDate });
    }
    if (f.minRating) {
      chips.push({ key: 'minRating', label: `Note ${f.minRating.replace('.', ',')}+ / 5` });
    }
    return chips;
  });

  ngOnInit(): void {
    this.referentialService.getCities().subscribe({ next: (d) => this.cities.set(d), error: () => {} });
    this.referentialService.getCategories().subscribe({ next: (d) => this.categories.set(d), error: () => {} });

    if (this.auth.userRole() === 'ORGANIZER') {
      this.favoriteService.list().subscribe({
        next: (favs) => this.favoriteIds.set(new Set(favs.map((f) => f.id))),
        error: () => {}
      });
    }

    this.subscriptions.add(
      this.route.queryParamMap.subscribe((qp) => {
        const fromUrl = this.readFiltersFromQueryParams(qp);
        if (!this.initialized || !this.sameFilters(fromUrl, this.filtersForm.getRawValue())) {
          this.initialized = true;
          this.filtersForm.patchValue(fromUrl, { emitEvent: false });
          this.filterSnapshot.set(fromUrl);
          this.loadResults();
        }
      })
    );

    this.subscriptions.add(
      this.filtersForm.valueChanges.subscribe(() => {
        this.filterSnapshot.set(this.filtersForm.getRawValue());
      })
    );

    this.subscriptions.add(
      this.filtersForm.valueChanges.pipe(debounceTime(250)).subscribe(() => {
        this.syncUrlParams();
        this.loadResults();
      })
    );
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
    this.searchSub?.unsubscribe();
  }

  onWindowScroll(): void {
    this.showMobileFab.set(window.scrollY > 240);
  }

  loadResults(): void {
    this.loading.set(true);
    this.searchSub?.unsubscribe();
    this.searchSub = this.proService.search(this.buildApiFilters()).subscribe({
      next: (data) => {
        this.professionals.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.professionals.set([]);
        this.loading.set(false);
      }
    });
  }

  selectCategory(categoryId: string): void {
    this.filtersForm.controls.categoryId.setValue(categoryId);
  }

  selectCity(cityId: string): void {
    this.filtersForm.controls.cityId.setValue(cityId);
  }

  selectRating(minRating: string): void {
    this.filtersForm.controls.minRating.setValue(minRating);
  }

  selectSort(sortBy: SortOption): void {
    this.filtersForm.controls.sortBy.setValue(sortBy);
  }

  budgetSliderValue(): number {
    const budget = this.filterSnapshot().maxBudget;
    return budget ? Number(budget) : 100000;
  }

  onBudgetRange(event: Event): void {
    const val = Number((event.target as HTMLInputElement).value);
    this.filtersForm.controls.maxBudget.setValue(val >= 100000 || val <= 0 ? '' : String(val));
  }

  setBudgetPreset(amount: number): void {
    const current = this.filtersForm.controls.maxBudget.value;
    this.filtersForm.controls.maxBudget.setValue(current === String(amount) ? '' : String(amount));
  }

  clearFilter(key: ActiveFilterChip['key']): void {
    this.filtersForm.controls[key].setValue('');
  }

  openMobileFilters(): void {
    this.mobileFiltersOpen.set(true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  resetFilters(): void {
    this.filtersForm.reset({
      query: '',
      cityId: '',
      categoryId: '',
      maxBudget: '',
      eventDate: '',
      minRating: '',
      sortBy: 'score'
    });
  }

  shortCatName(name: string): string {
    if (name === 'Photographe & Vidéaste') return 'Photo & Vidéo';
    if (name === 'Audiovisuel & Matériel') return 'Audiovisuel';
    return name;
  }

  resolveImg(url?: string | null): string | null {
    return this.proService.resolveImageUrl(url);
  }

  emptyStateHint(): string {
    const f = this.filterSnapshot();
    if (f.maxBudget) {
      return `Aucun prestataire trouvé sous ${formatAmount(f.maxBudget)} DH. Retirez le plafond de budget pour voir toutes les adresses disponibles.`;
    }
    if (f.eventDate) {
      return `Aucun prestataire n'est libre le ${formatLongDate(f.eventDate)} avec ces critères.`;
    }
    return 'Essayez une autre ville ou réinitialisez les filtres pour explorer tout le catalogue.';
  }

  toggleFavorite(proId: number): void {
    const updated = new Set(this.favoriteIds());
    if (updated.has(proId)) {
      this.favoriteService.remove(proId).subscribe({
        next: () => {
          updated.delete(proId);
          this.favoriteIds.set(updated);
          this.toast.info('Retiré de vos favoris.');
        },
        error: (err) => this.toast.error(extractApiError(err, 'Impossible de retirer ce favori.'))
      });
    } else {
      this.favoriteService.add(proId).subscribe({
        next: () => {
          updated.add(proId);
          this.favoriteIds.set(updated);
          this.toast.success('Ajouté à vos favoris. Retrouvez-le dans votre espace.');
        },
        error: (err) => this.toast.error(extractApiError(err, "Impossible d'ajouter ce favori."))
      });
    }
  }

  private readFiltersFromQueryParams(qp: { get(name: string): string | null }): SearchFiltersValue {
    const sort = qp.get('sortBy');
    const sortBy: SortOption =
      sort === 'rating' || sort === 'price_asc' || sort === 'price_desc' ? sort : 'score';
    return {
      query: qp.get('query') ?? '',
      cityId: qp.get('cityId') ?? '',
      categoryId: qp.get('categoryId') ?? '',
      maxBudget: qp.get('maxBudget') ?? '',
      eventDate: qp.get('eventDate') ?? '',
      minRating: qp.get('minRating') ?? '',
      sortBy
    };
  }

  private sameFilters(a: SearchFiltersValue, b: SearchFiltersValue): boolean {
    return (
      a.query === b.query &&
      a.cityId === b.cityId &&
      a.categoryId === b.categoryId &&
      a.maxBudget === b.maxBudget &&
      a.eventDate === b.eventDate &&
      a.minRating === b.minRating &&
      a.sortBy === b.sortBy
    );
  }

  private syncUrlParams(): void {
    const raw = this.filtersForm.getRawValue();
    const queryParams: Record<string, string | null> = {
      query: raw.query.trim() || null,
      cityId: raw.cityId || null,
      categoryId: raw.categoryId || null,
      maxBudget: raw.maxBudget || null,
      eventDate: raw.eventDate || null,
      minRating: raw.minRating || null,
      sortBy: raw.sortBy !== 'score' ? raw.sortBy : null
    };
    this.router.navigate([], { relativeTo: this.route, queryParams, replaceUrl: true });
  }

  private buildApiFilters() {
    const raw = this.filtersForm.getRawValue();
    return {
      query: raw.query || null,
      cityId: raw.cityId ? Number(raw.cityId) : null,
      categoryId: raw.categoryId ? Number(raw.categoryId) : null,
      maxBudget: raw.maxBudget ? Number(raw.maxBudget) : null,
      eventDate: raw.eventDate || null,
      minRating: raw.minRating ? Number(raw.minRating) : null,
      sortBy: raw.sortBy
    };
  }
}
