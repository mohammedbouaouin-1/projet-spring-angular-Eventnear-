import { DatePipe } from '@angular/common';
import { Component, OnDestroy, computed, effect, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { Subscription, filter } from 'rxjs';
import { NotificationItem } from './core/models/planner.models';
import { Category, City } from './core/models/referential.models';
import { AuthService } from './core/services/auth.service';
import { NotificationService } from './core/services/notification.service';
import { ReferentialService } from './core/services/referential.service';
import { ThemeService } from './core/services/theme.service';
import { formatRoleLabel, getInitials } from './core/utils/formatters';
import { IconComponent } from './shared/components/icon.component';
import { ToastContainerComponent } from './shared/components/toast-container.component';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, DatePipe, ToastContainerComponent, IconComponent],
  templateUrl: './app.html',
  styleUrl: './app.css',
  host: {
    '(document:keydown.escape)': 'closeMenus()',
    '(document:click)': 'onDocumentClick($event)',
    '(document:visibilitychange)': 'onVisibilityChange()',
    '(window:scroll)': 'onScroll()'
  }
})
export class App implements OnDestroy {
  protected readonly auth = inject(AuthService);
  protected readonly theme = inject(ThemeService);
  private readonly notificationService = inject(NotificationService);
  private readonly referentialService = inject(ReferentialService);
  private readonly router = inject(Router);

  protected readonly notifications = signal<NotificationItem[]>([]);
  protected readonly footerCategories = signal<Category[]>([]);
  protected readonly footerCities = signal<City[]>([]);
  protected readonly unreadCount = signal(0);
  protected readonly notifOpen = signal(false);
  protected readonly userMenuOpen = signal(false);
  protected readonly mobileMenuOpen = signal(false);
  protected readonly scrolled = signal(false);
  protected readonly isHome = signal(window.location.pathname === '/' || window.location.pathname === '');
  protected readonly currentYear = new Date().getFullYear();

  protected readonly userInitials = computed(() => {
    const user = this.auth.currentUser();
    return user ? getInitials(`${user.firstName} ${user.lastName}`, '') : '';
  });
  protected readonly userRoleLabel = computed(() => formatRoleLabel(this.auth.userRole()));

  private pollTimer: ReturnType<typeof setInterval> | null = null;
  private routerSub?: Subscription;
  private firstNavigation = true;

  constructor() {
    this.watchNavigation();
    this.loadFooterData();
    this.syncNotifications();
  }

  ngOnDestroy(): void {
    this.routerSub?.unsubscribe();
    this.stopPolling();
  }

  toggleNotifications(): void {
    const next = !this.notifOpen();
    this.userMenuOpen.set(false);
    this.notifOpen.set(next);
    if (next) {
      this.notificationService.list().subscribe({
        next: (list) => {
          this.notifications.set(list);
          this.unreadCount.set(list.filter((n) => !n.isRead).length);
        },
        error: () => {}
      });
    }
  }

  toggleUserMenu(): void {
    this.notifOpen.set(false);
    this.userMenuOpen.update((v) => !v);
  }

  logout(): void {
    this.closeMenus();
    this.auth.logout();
  }

  skipToContent(event: Event): void {
    event.preventDefault();
    document.getElementById('main-content')?.focus();
  }

  onScroll(): void {
    this.scrolled.set(window.scrollY > 8);
  }

  onVisibilityChange(): void {
    if (!document.hidden && this.auth.isAuthenticated()) {
      this.refreshUnreadCount();
    }
  }

  onDocumentClick(event: MouseEvent): void {
    const target = event.target as HTMLElement | null;
    if (this.notifOpen() && !target?.closest('.notif-wrap')) {
      this.notifOpen.set(false);
    }
    if (this.userMenuOpen() && !target?.closest('.user-menu-wrap')) {
      this.userMenuOpen.set(false);
    }
  }

  closeMenus(): void {
    this.mobileMenuOpen.set(false);
    this.notifOpen.set(false);
    this.userMenuOpen.set(false);
  }

  openNotification(item: NotificationItem): void {
    if (!item.isRead) {
      this.notificationService.markAsRead(item.id).subscribe({
        next: () => {
          this.notifications.update((list) =>
            list.map((n) => (n.id === item.id ? { ...n, isRead: true } : n))
          );
          this.unreadCount.update((c) => Math.max(0, c - 1));
        },
        error: () => {}
      });
    }
    this.notifOpen.set(false);
    this.navigateToNotification(item);
  }

  markAllRead(): void {
    if (this.unreadCount() === 0) return;
    this.notificationService.markAllAsRead().subscribe({
      next: () => {
        this.notifications.update((list) => list.map((n) => ({ ...n, isRead: true })));
        this.unreadCount.set(0);
      },
      error: () => {}
    });
  }

  private watchNavigation(): void {
    this.routerSub = this.router.events
      .pipe(filter((e): e is NavigationEnd => e instanceof NavigationEnd))
      .subscribe((nav) => {
        this.isHome.set(nav.urlAfterRedirects === '/' || nav.urlAfterRedirects === '');
        this.closeMenus();
        if (this.auth.isAuthenticated()) {
          this.refreshUnreadCount();
        }
        if (this.firstNavigation) {
          this.firstNavigation = false;
          return;
        }
        document.getElementById('main-content')?.focus({ preventScroll: true });
      });
  }

  private loadFooterData(): void {
    this.referentialService.getCategories().subscribe({
      next: (cats) => this.footerCategories.set(cats.slice(0, 6)),
      error: () => {}
    });
    this.referentialService.getCities().subscribe({
      next: (cities) => this.footerCities.set(cities.slice(0, 6)),
      error: () => {}
    });
  }

  private syncNotifications(): void {
    effect(() => {
      if (this.auth.isAuthenticated()) {
        this.refreshUnreadCount();
        this.startPolling();
      } else {
        this.stopPolling();
        this.unreadCount.set(0);
        this.notifications.set([]);
        this.notifOpen.set(false);
      }
    });
  }

  private navigateToNotification(item: NotificationItem): void {
    const role = this.auth.userRole();
    const refType = item.referenceType ?? '';

    if (role === 'ORGANIZER' && refType === 'EVENT' && item.referenceId) {
      this.router.navigate(['/organizer/events', item.referenceId, 'planner']);
      return;
    }
    if (role === 'PROFESSIONAL') {
      const tab = this.proTabForNotification(refType);
      this.router.navigate(['/pro'], tab ? { queryParams: { tab } } : undefined);
      return;
    }
    this.router.navigate([this.auth.getDashboardRoute()]);
  }

  private proTabForNotification(refType: string): string | null {
    if (refType === 'QUOTE_REQUEST' || refType === 'PROPOSAL') return 'requests';
    if (refType === 'BOOKING') return 'bookings';
    if (refType === 'REVIEW') return 'reviews';
    return null;
  }

  private startPolling(): void {
    if (this.pollTimer) return;
    this.pollTimer = setInterval(() => {
      if (!document.hidden && this.auth.isAuthenticated()) {
        this.refreshUnreadCount();
      }
    }, 30000);
  }

  private stopPolling(): void {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  private refreshUnreadCount(): void {
    this.notificationService.unreadCount().subscribe({
      next: (res) => this.unreadCount.set(res.unreadCount),
      error: () => {}
    });
  }
}
