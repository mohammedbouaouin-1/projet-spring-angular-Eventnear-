import { DatePipe } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { ProfessionalCard, ProfessionalDetail, ReviewItem } from '../../core/models/professional.models';
import { Category } from '../../core/models/referential.models';
import { AuthService } from '../../core/services/auth.service';
import { ProfessionalService } from '../../core/services/professional.service';
import { ReferentialService } from '../../core/services/referential.service';
import { categoryImage, getInitials } from '../../core/utils/formatters';
import { IconComponent } from '../../shared/components/icon.component';
import { ProCardComponent } from '../../shared/components/pro-card.component';
import { RevealOnScrollDirective } from '../../shared/directives/reveal-on-scroll.directive';

interface FeaturedReview {
  id: number;
  comment: string;
  author: string;
  rating: number;
  createdAt: string;
  professionalId: number;
  professionalName: string;
  cityName: string;
  coverImage: string | null;
}

@Component({
  selector: 'app-home',
  imports: [RouterLink, DatePipe, ProCardComponent, RevealOnScrollDirective, IconComponent],
  templateUrl: './home.component.html',
  styleUrl: './home.component.css'
})
export class HomeComponent implements OnInit, OnDestroy {
  private readonly referentialService = inject(ReferentialService);
  private readonly proService = inject(ProfessionalService);
  protected readonly auth = inject(AuthService);

  protected readonly categories = signal<Category[]>([]);
  protected readonly allPros = signal<ProfessionalCard[]>([]);
  protected readonly featuredReviews = signal<FeaturedReview[]>([]);
  protected readonly loadingCats = signal(true);
  protected readonly loadingPros = signal(true);
  protected readonly loadError = signal(false);
  protected readonly activeSceneIndex = signal(0);
  protected readonly carouselPaused = signal(false);

  protected readonly starScale = [1, 2, 3, 4, 5] as const;
  protected readonly skeletons = [1, 2, 3, 4, 5, 6];
  protected readonly scenes = [
    { id: 'riad', label: 'Réception', image: '/images/hero-fes.jpg', alt: 'Cour de riad illuminée pour une réception à Fès' },
    { id: 'traiteur', label: 'Gastronomie', image: '/images/traiteur.jpg', alt: 'Service traiteur et table marocaine de mariage' },
    { id: 'salle', label: 'Salles', image: '/images/salle.jpg', alt: 'Grande salle de réception préparée pour un événement' },
    { id: 'decor', label: 'Décoration', image: '/images/decoration.jpg', alt: 'Décoration florale de table de réception' }
  ] as const;

  protected readonly featuredPros = computed(() => this.allPros().slice(0, 4));
  protected readonly verifiedCount = computed(
    () => this.allPros().filter((p) => p.verificationStatus === 'VERIFIED').length
  );

  protected readonly categoryCounts = computed(() => {
    const counts = new Map<string, number>();
    for (const pro of this.allPros()) {
      for (const name of pro.categories) {
        counts.set(name, (counts.get(name) ?? 0) + 1);
      }
    }
    return counts;
  });

  protected readonly orderedCategories = computed(() => {
    const cats = [...this.categories()];
    const counts = this.categoryCounts();
    if (counts.size === 0) return cats;
    return cats.sort((a, b) => {
      const diff = (counts.get(b.name) ?? 0) - (counts.get(a.name) ?? 0);
      return diff !== 0 ? diff : a.name.localeCompare(b.name, 'fr');
    });
  });

  readonly categoryImage = categoryImage;
  readonly getInitials = getInitials;

  private slideTimer: ReturnType<typeof setInterval> | null = null;

  ngOnInit(): void {
    this.loadCatalog();
    this.startCarousel();
  }

  ngOnDestroy(): void {
    this.stopCarousel();
  }

  loadCatalog(): void {
    this.loadError.set(false);
    this.loadingCats.set(true);
    this.loadingPros.set(true);

    this.referentialService.getCategories().subscribe({
      next: (data) => {
        this.categories.set(data);
        this.loadingCats.set(false);
      },
      error: () => {
        this.loadingCats.set(false);
        this.loadError.set(true);
      }
    });

    this.proService.search({ sortBy: 'score' }).subscribe({
      next: (list) => {
        this.allPros.set(list);
        this.loadingPros.set(false);
        this.loadFeaturedReviews(list);
      },
      error: () => {
        this.loadingPros.set(false);
        this.loadError.set(true);
      }
    });
  }

  isWideCategory(index: number, total: number): boolean {
    if (index < 2) return true;
    return total === 8 && index >= 6;
  }

  categoryCount(categoryName: string): number {
    return this.categoryCounts().get(categoryName) ?? 0;
  }

  nextSlide(): void {
    this.activeSceneIndex.update((i) => (i + 1) % this.scenes.length);
    this.restartCarousel();
  }

  prevSlide(): void {
    this.activeSceneIndex.update((i) => (i - 1 + this.scenes.length) % this.scenes.length);
    this.restartCarousel();
  }

  goToSlide(index: number): void {
    this.activeSceneIndex.set(index);
    this.restartCarousel();
  }

  private loadFeaturedReviews(list: ProfessionalCard[]): void {
    const candidates = list.filter((p) => p.reviewCount > 0).slice(0, 3);
    if (candidates.length === 0) return;

    forkJoin(
      candidates.map((p) => this.proService.getPublicDetail(p.id).pipe(catchError(() => of(null))))
    ).subscribe((details) => {
      const usedAuthors = new Set<string>();
      const collected: FeaturedReview[] = [];

      for (let i = 0; i < details.length; i++) {
        const detail = details[i];
        if (!detail) continue;

        const review = this.pickBestReview(detail, usedAuthors);
        if (!review?.comment) continue;

        usedAuthors.add(review.organizerName);
        const fallbackImg = detail.services.flatMap((s) => s.images)[0]?.imageUrl ?? null;
        const coverImage = this.proService.resolveImageUrl(candidates[i].coverImageUrl ?? fallbackImg);

        collected.push({
          id: review.id,
          comment: review.comment,
          author: review.organizerName,
          rating: review.rating,
          createdAt: review.createdAt,
          professionalId: detail.id,
          professionalName: detail.businessName,
          cityName: detail.primaryCityName,
          coverImage
        });
      }

      this.featuredReviews.set(collected);
    });
  }

  private pickBestReview(detail: ProfessionalDetail, usedAuthors: Set<string>): ReviewItem | undefined {
    const valid = detail.reviews
      .filter((r) => r.comment && r.comment.trim().length > 20)
      .sort((a, b) => b.rating - a.rating);
    return valid.find((r) => !usedAuthors.has(r.organizerName)) ?? valid[0];
  }

  private startCarousel(): void {
    if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) {
      return;
    }
    this.slideTimer = setInterval(() => {
      if (!this.carouselPaused()) {
        this.activeSceneIndex.update((i) => (i + 1) % this.scenes.length);
      }
    }, 5000);
  }

  private stopCarousel(): void {
    if (this.slideTimer) {
      clearInterval(this.slideTimer);
      this.slideTimer = null;
    }
  }

  private restartCarousel(): void {
    this.stopCarousel();
    this.startCarousel();
  }
}
