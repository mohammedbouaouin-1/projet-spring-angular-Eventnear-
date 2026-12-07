import { DecimalPipe } from '@angular/common';
import { Component, computed, inject, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ProfessionalCard } from '../../core/models/professional.models';
import { ProfessionalService } from '../../core/services/professional.service';
import { getInitials } from '../../core/utils/formatters';
import { IconComponent } from './icon.component';

const COVER_GRADIENTS = [
  'linear-gradient(135deg, #0b1f3a 0%, #0d9488 100%)',
  'linear-gradient(135deg, #1b365d 0%, #c26a3d 100%)',
  'linear-gradient(135deg, #134e4a 0%, #0f766e 100%)',
  'linear-gradient(135deg, #1e293b 0%, #d97706 100%)'
];

@Component({
  selector: 'app-pro-card',
  imports: [RouterLink, DecimalPipe, IconComponent],
  templateUrl: './pro-card.component.html',
  styleUrl: './pro-card.component.css'
})
export class ProCardComponent {
  private readonly proService = inject(ProfessionalService);

  readonly pro = input.required<ProfessionalCard>();
  readonly compact = input(false);
  readonly favoritable = input(false);
  readonly favorite = input(false);
  readonly favoriteToggle = output<number>();

  protected readonly image = computed(() => this.proService.resolveImageUrl(this.pro().coverImageUrl));
  protected readonly secondaryImage = computed(() => this.proService.resolveImageUrl(this.pro().secondaryImageUrl));
  protected readonly initials = computed(() => getInitials(this.pro().businessName));
  protected readonly gradient = computed(() => COVER_GRADIENTS[this.pro().id % COVER_GRADIENTS.length]);
}
