import { Component, computed, input, output } from '@angular/core';
import { IconComponent } from './icon.component';

export interface LightboxPhoto {
  url: string;
  caption: string;
}

@Component({
  selector: 'app-photo-lightbox',
  imports: [IconComponent],
  templateUrl: './photo-lightbox.component.html',
  styleUrl: './photo-lightbox.component.css',
  host: {
    '(document:keydown.escape)': 'onEscape()',
    '(document:keydown.arrowleft)': 'onPrev()',
    '(document:keydown.arrowright)': 'onNext()'
  }
})
export class PhotoLightboxComponent {
  readonly brand = input<string>('');
  readonly photos = input.required<LightboxPhoto[]>();
  readonly activeIndex = input<number | null>(null);

  readonly closed = output<void>();
  readonly indexChange = output<number>();

  protected readonly currentPhoto = computed<LightboxPhoto | null>(() => {
    const idx = this.activeIndex();
    const list = this.photos();
    if (idx === null || idx < 0 || idx >= list.length) {
      return null;
    }
    return list[idx];
  });

  onEscape(): void {
    if (this.activeIndex() !== null) {
      this.closed.emit();
    }
  }

  onPrev(): void {
    const idx = this.activeIndex();
    const total = this.photos().length;
    if (idx === null || total < 2) return;
    this.indexChange.emit((idx - 1 + total) % total);
  }

  onNext(): void {
    const idx = this.activeIndex();
    const total = this.photos().length;
    if (idx === null || total < 2) return;
    this.indexChange.emit((idx + 1) % total);
  }

  select(index: number): void {
    this.indexChange.emit(index);
  }

  onBackdropClick(event: MouseEvent): void {
    if (event.target === event.currentTarget) {
      this.closed.emit();
    }
  }
}
