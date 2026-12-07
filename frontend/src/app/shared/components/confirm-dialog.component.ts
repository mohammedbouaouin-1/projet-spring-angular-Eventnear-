import { Component, ElementRef, effect, input, output, viewChild } from '@angular/core';

export interface ConfirmDialogConfig {
  title: string;
  message: string;
  confirmLabel: string;
  tone: 'danger' | 'accent';
  onConfirm: () => void;
}

@Component({
  selector: 'app-confirm-dialog',
  host: {
    '(document:keydown.escape)': 'onEscape()'
  },
  template: `
    @if (open()) {
      <div class="cd-backdrop" (click)="onBackdropClick($event)">
        <div
          #dialogBox
          class="card cd-box"
          role="dialog"
          aria-modal="true"
          [attr.aria-labelledby]="titleId"
          tabindex="-1"
        >
          <h3 [id]="titleId" class="cd-title">{{ title() }}</h3>
          <p class="cd-msg">{{ message() }}</p>
          <div class="cd-actions">
            <button type="button" class="btn btn-outline btn-sm" (click)="cancelled.emit()">
              {{ cancelLabel() }}
            </button>
            <button
              type="button"
              class="btn btn-sm"
              [class.btn-danger]="tone() === 'danger'"
              [class.btn-accent]="tone() !== 'danger'"
              (click)="confirmed.emit()"
            >
              {{ confirmLabel() }}
            </button>
          </div>
        </div>
      </div>
    }
  `,
  styles: [`
    .cd-backdrop {
      position: fixed;
      inset: 0;
      z-index: 220;
      background: rgba(11, 25, 44, 0.56);
      backdrop-filter: blur(4px);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 1rem;
      animation: cdFade 0.16s ease;
    }
    .cd-box {
      width: min(440px, 100%);
      padding: 1.5rem;
      border-radius: var(--radius);
      background: var(--surface);
      border: 1px solid var(--border);
      box-shadow: var(--shadow-lg);
      outline: none;
    }
    .cd-title {
      margin: 0 0 0.55rem;
      font-size: 1.12rem;
      color: var(--heading);
    }
    .cd-msg {
      margin: 0 0 1.35rem;
      font-size: var(--fs-sm);
      color: var(--muted);
      line-height: 1.55;
      white-space: pre-line;
    }
    .cd-actions {
      display: flex;
      justify-content: flex-end;
      gap: 0.6rem;
      flex-wrap: wrap;
    }
    .btn-danger {
      background: var(--danger);
      border-color: var(--danger);
      color: #ffffff;
    }
    .btn-danger:hover {
      filter: brightness(0.92);
    }
    @keyframes cdFade {
      from { opacity: 0; }
      to { opacity: 1; }
    }
  `]
})
export class ConfirmDialogComponent {
  readonly open = input<boolean>(false);
  readonly title = input.required<string>();
  readonly message = input.required<string>();
  readonly confirmLabel = input('Confirmer');
  readonly cancelLabel = input('Annuler');
  readonly tone = input<'danger' | 'accent'>('danger');

  readonly confirmed = output<void>();
  readonly cancelled = output<void>();

  protected readonly titleId = 'confirm-dialog-title';
  private readonly dialogBox = viewChild<ElementRef<HTMLElement>>('dialogBox');

  constructor() {
    effect(() => {
      if (this.open()) {
        setTimeout(() => this.dialogBox()?.nativeElement.focus());
      }
    });
  }

  onEscape(): void {
    if (this.open()) {
      this.cancelled.emit();
    }
  }

  onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.cancelled.emit();
    }
  }
}
