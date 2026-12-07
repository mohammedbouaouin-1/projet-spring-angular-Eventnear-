import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { extractApiError } from '../../../core/utils/api-error.util';
import { IconComponent } from '../../../shared/components/icon.component';

@Component({
  selector: 'app-forgot-password',
  imports: [ReactiveFormsModule, RouterLink, IconComponent],
  templateUrl: './forgot-password.component.html',
  styleUrl: './forgot-password.component.css'
})
export class ForgotPasswordComponent {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);

  protected readonly showResetStep = signal(false);
  protected readonly loading = signal(false);
  protected readonly showPassword = signal(false);
  protected readonly feedback = signal<string | null>(null);
  protected readonly errorMsg = signal<string | null>(null);

  protected readonly requestForm = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]]
  });

  protected readonly resetForm = this.fb.nonNullable.group({
    token: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(8)]]
  });

  requestCode(): void {
    if (this.requestForm.invalid) return;
    this.loading.set(true);
    this.errorMsg.set(null);

    this.auth.forgotPassword(this.requestForm.controls.email.value).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.feedback.set(res.message);
        this.showResetStep.set(true);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMsg.set(extractApiError(err, 'Erreur lors de la demande.'));
      }
    });
  }

  submitReset(): void {
    if (this.resetForm.invalid) return;
    this.loading.set(true);
    this.errorMsg.set(null);

    const { token, newPassword } = this.resetForm.getRawValue();
    this.auth.resetPassword(token, newPassword).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.feedback.set(res.message);
        this.resetForm.reset();
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMsg.set(extractApiError(err, 'Code invalide ou expiré.'));
      }
    });
  }
}
