import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DatePipe, DecimalPipe } from '@angular/common';
import {
  AdminCategory,
  AdminCity,
  AdminEventType,
  AdminProfessional,
  AdminService,
  GlobalStats
} from '../../core/services/admin.service';
import { ToastService } from '../../core/services/toast.service';
import { ReferentialService } from '../../core/services/referential.service';
import { extractApiError } from '../../core/utils/api-error.util';
import {
  formatModerationStatus,
  formatRoleLabel,
  formatVerificationStatus,
  getInitials
} from '../../core/utils/formatters';
import { User, UserRole } from '../../core/models/auth.models';
import { ModerationStatus, ReviewItem, VerificationStatus } from '../../core/models/professional.models';
import { KpiCardComponent } from '../../shared/components/kpi-card.component';
import { EmptyStateComponent } from '../../shared/components/empty-state.component';
import { IconComponent } from '../../shared/components/icon.component';
import { ConfirmDialogComponent, ConfirmDialogConfig } from '../../shared/components/confirm-dialog.component';

type AdminTab = 'overview' | 'professionals' | 'referentials' | 'moderation';
type ProStatusFilter = 'ALL' | VerificationStatus;
type ReviewStatusFilter = 'ALL' | ModerationStatus;
type UserRoleFilter = 'ALL' | UserRole;

@Component({
  selector: 'app-admin-workspace',
  imports: [
    FormsModule,
    RouterLink,
    DatePipe,
    DecimalPipe,
    KpiCardComponent,
    EmptyStateComponent,
    IconComponent,
    ConfirmDialogComponent
  ],
  templateUrl: './admin-workspace.component.html',
  styleUrl: './admin-workspace.component.css'
})
export class AdminWorkspaceComponent implements OnInit {
  private readonly adminService = inject(AdminService);
  private readonly referentialService = inject(ReferentialService);
  private readonly toast = inject(ToastService);

  protected readonly activeTab = signal<AdminTab>('overview');
  protected readonly loading = signal(false);
  protected readonly stats = signal<GlobalStats | null>(null);
  protected readonly professionals = signal<AdminProfessional[]>([]);
  protected readonly users = signal<User[]>([]);
  protected readonly reviews = signal<ReviewItem[]>([]);
  protected readonly cities = signal<AdminCity[]>([]);
  protected readonly categories = signal<AdminCategory[]>([]);
  protected readonly eventTypes = signal<AdminEventType[]>([]);

  protected readonly proQuery = signal('');
  protected readonly proStatusFilter = signal<ProStatusFilter>('ALL');
  protected readonly reviewStatusFilter = signal<ReviewStatusFilter>('ALL');
  protected readonly userQuery = signal('');
  protected readonly userRoleFilter = signal<UserRoleFilter>('ALL');
  protected readonly pendingConfirm = signal<ConfirmDialogConfig | null>(null);

  protected newCityName = '';
  protected newCategoryName = '';
  protected newEventTypeName = '';

  protected readonly initials = getInitials;
  protected readonly formatVerificationStatus = formatVerificationStatus;
  protected readonly formatModerationStatus = formatModerationStatus;
  protected readonly formatRole = formatRoleLabel;

  protected readonly pendingPros = computed(() =>
    this.professionals().filter((p) => p.verificationStatus === 'PENDING')
  );

  protected readonly proCounts = computed(() => {
    let pending = 0;
    let verified = 0;
    let rejected = 0;
    for (const p of this.professionals()) {
      if (p.verificationStatus === 'PENDING') pending++;
      else if (p.verificationStatus === 'VERIFIED') verified++;
      else if (p.verificationStatus === 'REJECTED') rejected++;
    }
    return { pending, verified, rejected };
  });

  protected readonly reviewCounts = computed(() => {
    let published = 0;
    let flagged = 0;
    let hidden = 0;
    for (const r of this.reviews()) {
      if (r.moderationStatus === 'PUBLISHED') published++;
      else if (r.moderationStatus === 'FLAGGED') flagged++;
      else if (r.moderationStatus === 'HIDDEN') hidden++;
    }
    return { published, flagged, hidden };
  });

  protected readonly userCounts = computed(() => {
    let organizers = 0;
    let professionals = 0;
    let admins = 0;
    for (const u of this.users()) {
      if (u.role === 'ORGANIZER') organizers++;
      else if (u.role === 'PROFESSIONAL') professionals++;
      else if (u.role === 'ADMIN') admins++;
    }
    return { organizers, professionals, admins };
  });

  protected readonly refCounts = computed(() => ({
    cities: this.cities().filter((c) => c.active).length,
    categories: this.categories().filter((c) => c.active).length,
    eventTypes: this.eventTypes().filter((e) => e.active).length
  }));

  protected readonly verificationRate = computed(() => {
    const s = this.stats();
    if (!s || s.totalProfessionals === 0) return 0;
    return Math.round((s.verifiedProfessionals / s.totalProfessionals) * 100);
  });

  protected readonly bookingConfirmRate = computed(() => {
    const s = this.stats();
    if (!s || s.totalBookings === 0) return 0;
    return Math.round((s.confirmedBookings / s.totalBookings) * 100);
  });

  protected readonly organizerShare = computed(() => {
    const s = this.stats();
    const total = (s?.totalOrganizers ?? 0) + (s?.totalProfessionals ?? 0);
    if (!s || total === 0) return 0;
    return Math.round((s.totalOrganizers / total) * 100);
  });

  protected readonly proShare = computed(() => {
    const s = this.stats();
    const total = (s?.totalOrganizers ?? 0) + (s?.totalProfessionals ?? 0);
    if (!s || total === 0) return 0;
    return 100 - this.organizerShare();
  });

  protected readonly filteredProfessionals = computed(() => {
    const q = this.proQuery().trim().toLowerCase();
    const status = this.proStatusFilter();
    return this.professionals().filter((p) => {
      if (status !== 'ALL' && p.verificationStatus !== status) return false;
      if (!q) return true;
      return (
        p.businessName.toLowerCase().includes(q) ||
        p.ownerName.toLowerCase().includes(q) ||
        p.ownerEmail.toLowerCase().includes(q) ||
        p.primaryCityName.toLowerCase().includes(q)
      );
    });
  });

  protected readonly filteredReviews = computed(() => {
    const status = this.reviewStatusFilter();
    if (status === 'ALL') return this.reviews();
    return this.reviews().filter((r) => r.moderationStatus === status);
  });

  protected readonly filteredUsers = computed(() => {
    const q = this.userQuery().trim().toLowerCase();
    const role = this.userRoleFilter();
    return this.users().filter((u) => {
      if (role !== 'ALL' && u.role !== role) return false;
      if (!q) return true;
      return (
        `${u.firstName} ${u.lastName}`.toLowerCase().includes(q) ||
        u.email.toLowerCase().includes(q) ||
        formatRoleLabel(u.role).toLowerCase().includes(q)
      );
    });
  });

  ngOnInit(): void {
    this.loadAll();
  }

  executePendingConfirm(): void {
    const action = this.pendingConfirm();
    this.pendingConfirm.set(null);
    action?.onConfirm();
  }

  askRejectPro(p: AdminProfessional): void {
    this.pendingConfirm.set({
      title: 'Rejeter ce profil prestataire ?',
      message: `Le profil « ${p.businessName} » ne sera plus visible publiquement dans le catalogue.`,
      confirmLabel: 'Rejeter',
      tone: 'danger',
      onConfirm: () => this.verifyPro(p.id, 'REJECTED')
    });
  }

  askHideReview(r: ReviewItem): void {
    this.pendingConfirm.set({
      title: 'Masquer cet avis client ?',
      message: `L'avis ${r.rating}/5 de ${r.organizerName} sur « ${r.professionalName} » sera masqué et exclu du calcul de la note moyenne.`,
      confirmLabel: 'Masquer',
      tone: 'danger',
      onConfirm: () => this.moderateReview(r.id, 'HIDDEN')
    });
  }

  askToggleUser(u: User): void {
    if (!u.active) {
      this.toggleUser(u.id);
      return;
    }
    this.pendingConfirm.set({
      title: 'Désactiver ce compte utilisateur ?',
      message: `${u.firstName} ${u.lastName} (${u.email}) ne pourra plus se connecter à la plateforme tant que son compte restera désactivé.`,
      confirmLabel: 'Désactiver',
      tone: 'danger',
      onConfirm: () => this.toggleUser(u.id)
    });
  }

  refreshAll(): void {
    this.loadAll(true);
  }

  openPendingProfessionals(): void {
    this.proStatusFilter.set('PENDING');
    this.activeTab.set('professionals');
  }

  resetProFilters(): void {
    this.proQuery.set('');
    this.proStatusFilter.set('ALL');
  }

  verifyPro(id: number, status: VerificationStatus): void {
    this.adminService.verifyProfessional(id, status).subscribe({
      next: () => {
        this.toast.success(status === 'VERIFIED' ? 'Prestataire validé avec succès.' : 'Profil prestataire rejeté.');
        this.loadProfessionals();
        this.loadStats();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Action impossible pour le moment.'))
    });
  }

  moderateReview(id: number, status: ModerationStatus): void {
    this.adminService.moderateReview(id, status).subscribe({
      next: () => {
        this.toast.success(status === 'PUBLISHED' ? 'Avis publié.' : 'Avis masqué.');
        this.loadReviews();
        this.loadStats();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Modération impossible pour le moment.'))
    });
  }

  toggleUser(id: number): void {
    this.adminService.toggleUserActive(id).subscribe({
      next: () => {
        this.toast.info('Statut du compte mis à jour.');
        this.loadUsers();
        this.loadStats();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Action impossible pour le moment.'))
    });
  }

  addCity(): void {
    if (!this.newCityName.trim()) return;
    this.adminService.createCity(this.newCityName).subscribe({
      next: () => {
        this.newCityName = '';
        this.referentialService.invalidateCache();
        this.toast.success('Ville ajoutée.');
        this.loadCities();
      },
      error: (err) => this.toast.error(extractApiError(err, "Impossible d'ajouter cette ville."))
    });
  }

  toggleCity(id: number): void {
    this.adminService.toggleCity(id).subscribe({
      next: () => {
        this.referentialService.invalidateCache();
        this.loadCities();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Mise à jour de la ville impossible.'))
    });
  }

  addCategory(): void {
    if (!this.newCategoryName.trim()) return;
    this.adminService.createCategory(this.newCategoryName).subscribe({
      next: () => {
        this.newCategoryName = '';
        this.referentialService.invalidateCache();
        this.toast.success('Catégorie ajoutée.');
        this.loadCategories();
      },
      error: (err) => this.toast.error(extractApiError(err, "Impossible d'ajouter cette catégorie."))
    });
  }

  toggleCategory(id: number): void {
    this.adminService.toggleCategory(id).subscribe({
      next: () => {
        this.referentialService.invalidateCache();
        this.loadCategories();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Mise à jour de la catégorie impossible.'))
    });
  }

  addEventType(): void {
    if (!this.newEventTypeName.trim()) return;
    this.adminService.createEventType(this.newEventTypeName).subscribe({
      next: () => {
        this.newEventTypeName = '';
        this.referentialService.invalidateCache();
        this.toast.success("Type d'événement ajouté.");
        this.loadEventTypes();
      },
      error: (err) => this.toast.error(extractApiError(err, "Impossible d'ajouter ce type d'événement."))
    });
  }

  toggleEventType(id: number): void {
    this.adminService.toggleEventType(id).subscribe({
      next: () => {
        this.referentialService.invalidateCache();
        this.loadEventTypes();
      },
      error: (err) => this.toast.error(extractApiError(err, "Mise à jour du type d'événement impossible."))
    });
  }

  private loadAll(notify = false): void {
    this.loadStats(notify);
    this.loadProfessionals();
    this.loadUsers();
    this.loadReviews();
    this.loadCities();
    this.loadCategories();
    this.loadEventTypes();
  }

  private loadStats(notify = false): void {
    this.loading.set(true);
    this.adminService.getStats().subscribe({
      next: (data) => {
        this.stats.set(data);
        this.loading.set(false);
        if (notify) this.toast.info('Données actualisées.');
      },
      error: () => this.loading.set(false)
    });
  }

  private loadProfessionals(): void {
    this.adminService.listProfessionals().subscribe({ next: (d) => this.professionals.set(d), error: () => {} });
  }

  private loadUsers(): void {
    this.adminService.listUsers().subscribe({ next: (d) => this.users.set(d), error: () => {} });
  }

  private loadReviews(): void {
    this.adminService.listReviews().subscribe({ next: (d) => this.reviews.set(d), error: () => {} });
  }

  private loadCities(): void {
    this.adminService.listCities().subscribe({ next: (d) => this.cities.set(d), error: () => {} });
  }

  private loadCategories(): void {
    this.adminService.listCategories().subscribe({ next: (d) => this.categories.set(d), error: () => {} });
  }

  private loadEventTypes(): void {
    this.adminService.listEventTypes().subscribe({ next: (d) => this.eventTypes.set(d), error: () => {} });
  }
}
