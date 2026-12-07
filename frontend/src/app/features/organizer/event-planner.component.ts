import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { EventPlannerData, ProposalItem } from '../../core/models/planner.models';
import { PlannerService } from '../../core/services/planner.service';
import { ToastService } from '../../core/services/toast.service';
import { extractApiError } from '../../core/utils/api-error.util';
import {
  formatAmount,
  formatBookingStatus,
  formatEventServiceStatus,
  formatProposalStatus,
  formatQuoteRequestStatus,
  todayIso
} from '../../core/utils/formatters';
import { ConfirmDialogComponent, ConfirmDialogConfig } from '../../shared/components/confirm-dialog.component';
import { IconComponent } from '../../shared/components/icon.component';

@Component({
  selector: 'app-event-planner',
  imports: [RouterLink, DatePipe, DecimalPipe, FormsModule, ConfirmDialogComponent, IconComponent],
  templateUrl: './event-planner.component.html',
  styleUrl: './event-planner.component.css'
})
export class EventPlannerComponent implements OnInit {
  private readonly route = inject(ActivatedRoute);
  private readonly plannerService = inject(PlannerService);
  private readonly toast = inject(ToastService);

  protected readonly data = signal<EventPlannerData | null>(null);
  protected readonly loading = signal(true);
  protected readonly busyId = signal<number | null>(null);
  protected readonly cancellingBookingId = signal<number | null>(null);
  protected readonly reviewingBookingId = signal<number | null>(null);
  protected readonly hoverRating = signal(0);
  protected readonly pendingConfirm = signal<ConfirmDialogConfig | null>(null);

  protected readonly today = todayIso();
  protected cancelReason = '';
  protected reviewRating = 5;
  protected reviewComment = '';

  readonly formatBookingStatus = formatBookingStatus;
  readonly formatEventServiceStatus = formatEventServiceStatus;
  readonly formatProposalStatus = formatProposalStatus;
  readonly formatQuoteRequestStatus = formatQuoteRequestStatus;

  private eventId = 0;

  protected readonly confirmedPercent = computed(() => {
    const budget = this.data()?.budget;
    if (!budget || budget.totalBudget <= 0) return 0;
    return Math.min(100, Math.round((budget.confirmedAmount / budget.totalBudget) * 100));
  });

  protected readonly pendingPercent = computed(() => {
    const budget = this.data()?.budget;
    if (!budget || budget.totalBudget <= 0) return 0;
    const raw = Math.round((budget.pendingAmount / budget.totalBudget) * 100);
    return Math.min(100 - this.confirmedPercent(), raw);
  });

  protected readonly budgetHumanSentence = computed(() => {
    const budget = this.data()?.budget;
    if (!budget) return '';
    if (budget.overBudget) {
      return `Vos prestations confirmées dépassent votre budget de ${formatAmount(Math.abs(budget.remainingBudget))} DH.`;
    }
    if (budget.atRisk) {
      return 'Si vos réservations en attente sont confirmées, votre budget global sera dépassé.';
    }
    return `Vous êtes dans votre budget, avec ${formatAmount(budget.remainingBudget)} DH encore disponibles.`;
  });

  protected readonly servicesHumanSentence = computed(() => {
    const services = this.data()?.event.services ?? [];
    const remaining = services.filter((s) => s.status !== 'CONFIRMED').map((s) => s.categoryName);
    if (remaining.length === 0) return 'Toutes vos prestations sont confirmées.';
    return `Il vous reste ${remaining.length} prestation(s) à finaliser : ${remaining.join(', ')}.`;
  });

  ngOnInit(): void {
    this.route.paramMap.subscribe((params) => {
      this.eventId = Number(params.get('id'));
      this.loading.set(true);
      this.loadPlanner();
    });
  }

  executePendingConfirm(): void {
    const action = this.pendingConfirm();
    this.pendingConfirm.set(null);
    action?.onConfirm();
  }

  askAcceptProposal(proposal: ProposalItem): void {
    const budget = this.data()?.budget;
    const price = proposal.proposedPrice ?? 0;
    let message = `Vous allez accepter le devis de ${proposal.professionalName} (${proposal.categoryName}) pour ${formatAmount(price)} DH.`;

    if (budget) {
      const projected = budget.confirmedAmount + budget.pendingAmount + price;
      const remainingAfter = budget.totalBudget - projected;
      const pct = budget.totalBudget > 0 ? Math.round((projected / budget.totalBudget) * 100) : 0;
      message += `\n\nImpact budget : ${formatAmount(projected)} DH engagés sur ${formatAmount(budget.totalBudget)} DH (${pct} %).`;
      message += remainingAfter < 0
        ? ` Attention : dépassement estimé de ${formatAmount(Math.abs(remainingAfter))} DH.`
        : ` Il vous restera ${formatAmount(remainingAfter)} DH disponibles.`;
    }

    this.pendingConfirm.set({
      title: 'Accepter ce devis ?',
      message,
      confirmLabel: 'Confirmer le devis',
      tone: 'accent',
      onConfirm: () => this.acceptProposal(proposal.id)
    });
  }

  askRejectProposal(proposal: ProposalItem): void {
    this.pendingConfirm.set({
      title: 'Refuser ce devis ?',
      message: `La proposition de ${proposal.professionalName} (${formatAmount(proposal.proposedPrice)} DH) sera marquée comme refusée.`,
      confirmLabel: 'Refuser',
      tone: 'danger',
      onConfirm: () => this.rejectProposal(proposal.id)
    });
  }

  printRoadmap(): void {
    window.print();
  }

  isProposalExpired(validUntil: string): boolean {
    return !!validUntil && validUntil < this.today;
  }

  canCompleteBooking(eventDate: string): boolean {
    return !eventDate || eventDate <= this.today;
  }

  openReviewPanel(bookingId: number): void {
    this.cancellingBookingId.set(null);
    this.reviewingBookingId.set(bookingId);
  }

  openCancelPanel(bookingId: number): void {
    this.reviewingBookingId.set(null);
    this.cancellingBookingId.set(bookingId);
  }

  isLowestForCategory(proposalId: number, categoryName: string): boolean {
    const sameCategory = (this.data()?.proposals ?? []).filter(
      (p) => p.categoryName === categoryName && p.status === 'PENDING'
    );
    if (sameCategory.length < 2) return false;
    const minPrice = Math.min(...sameCategory.map((p) => p.proposedPrice));
    return sameCategory.some((p) => p.id === proposalId && p.proposedPrice === minPrice);
  }

  loadPlanner(): void {
    this.plannerService.getEventPlanner(this.eventId).subscribe({
      next: (res) => {
        this.data.set(res);
        this.loading.set(false);
      },
      error: (err) => {
        this.toast.error(extractApiError(err, 'Impossible de charger cet événement.'));
        this.loading.set(false);
      }
    });
  }

  acceptProposal(proposalId: number): void {
    this.busyId.set(proposalId);
    this.plannerService.acceptProposal(proposalId).subscribe({
      next: () => {
        this.busyId.set(null);
        this.toast.success('Proposition acceptée. En attente de confirmation du prestataire.');
        this.loadPlanner();
      },
      error: (err) => {
        this.busyId.set(null);
        this.toast.error(extractApiError(err, "Cette action n'a pas pu aboutir."));
      }
    });
  }

  rejectProposal(proposalId: number): void {
    this.busyId.set(proposalId);
    this.plannerService.rejectProposal(proposalId).subscribe({
      next: () => {
        this.busyId.set(null);
        this.toast.info('Proposition refusée.');
        this.loadPlanner();
      },
      error: (err) => {
        this.busyId.set(null);
        this.toast.error(extractApiError(err, "Cette action n'a pas pu aboutir."));
      }
    });
  }

  confirmCancel(bookingId: number): void {
    if (!this.cancelReason.trim()) {
      this.toast.error("Indiquez un motif d'annulation.");
      return;
    }
    this.plannerService.cancelBookingAsOrganizer(bookingId, this.cancelReason).subscribe({
      next: () => {
        this.cancellingBookingId.set(null);
        this.cancelReason = '';
        this.toast.info('Réservation annulée.');
        this.loadPlanner();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Annulation impossible.'))
    });
  }

  completeBooking(bookingId: number): void {
    this.plannerService.completeBookingAsOrganizer(bookingId).subscribe({
      next: () => {
        this.toast.success('Prestation marquée comme terminée.');
        this.loadPlanner();
      },
      error: (err) => this.toast.error(extractApiError(err, "Clôture impossible avant la date de l'événement."))
    });
  }

  submitReview(bookingId: number): void {
    this.plannerService.submitReview(bookingId, this.reviewRating, this.reviewComment).subscribe({
      next: () => {
        this.reviewingBookingId.set(null);
        this.reviewComment = '';
        this.reviewRating = 5;
        this.toast.success('Votre avis vérifié a été publié.');
        this.loadPlanner();
      },
      error: (err) => this.toast.error(extractApiError(err, 'Impossible de publier cet avis.'))
    });
  }
}
