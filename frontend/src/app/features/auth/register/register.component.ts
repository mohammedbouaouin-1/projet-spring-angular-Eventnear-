import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { extractApiError } from '../../../core/utils/api-error.util';
import { IconComponent } from '../../../shared/components/icon.component';

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink, IconComponent],
  templateUrl: './register.component.html',
  styleUrl: './register.component.css'
})
export class RegisterComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);

  protected readonly loading = signal(false);
  protected readonly showPassword = signal(false);
  protected readonly errorMessage = signal<string | null>(null);
  protected readonly isProMode = signal(false);

  protected readonly form = this.fb.nonNullable.group({
    role: ['ORGANIZER' as 'ORGANIZER' | 'PROFESSIONAL', [Validators.required]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email]],
    phone: [''],
    password: ['', [Validators.required, Validators.minLength(8)]]
  });

  ngOnInit(): void {
    this.route.queryParamMap.subscribe((params) => {
      const isPro = params.get('role') === 'PROFESSIONAL';
      this.setRole(isPro ? 'PROFESSIONAL' : 'ORGANIZER');
    });
  }

  setRole(role: 'ORGANIZER' | 'PROFESSIONAL'): void {
    this.form.controls.role.setValue(role);
    this.isProMode.set(role === 'PROFESSIONAL');
  }

  submit(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.loading.set(true);
    this.errorMessage.set(null);

    this.authService.register(this.form.getRawValue()).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.router.navigate([this.authService.getDashboardRoute(res.user.role)]);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(extractApiError(err, 'Impossible de créer le compte pour le moment.'));
      }
    });
  }
}
