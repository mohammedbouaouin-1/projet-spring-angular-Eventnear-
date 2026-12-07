import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { ToastService } from '../../../core/services/toast.service';
import { extractApiError } from '../../../core/utils/api-error.util';
import { formatRoleLabel, getInitials } from '../../../core/utils/formatters';
import { IconComponent } from '../../../shared/components/icon.component';

@Component({
  selector: 'app-profile',
  imports: [ReactiveFormsModule, RouterLink, IconComponent],
  templateUrl: './profile.component.html',
  styleUrl: './profile.component.css'
})
export class ProfileComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  protected readonly auth = inject(AuthService);
  private readonly toast = inject(ToastService);

  protected readonly savingProfile = signal(false);
  protected readonly savingPassword = signal(false);
  protected readonly showCurrent = signal(false);
  protected readonly showNext = signal(false);

  protected readonly initials = computed(() => {
    const user = this.auth.currentUser();
    return user ? getInitials(`${user.firstName} ${user.lastName}`, 'U') : 'U';
  });

  protected readonly roleLabel = computed(() => formatRoleLabel(this.auth.userRole()));

  protected readonly profileForm = this.fb.nonNullable.group({
    firstName: ['', [Validators.required]],
    lastName: ['', [Validators.required]],
    phone: ['']
  });

  protected readonly passwordForm = this.fb.nonNullable.group({
    currentPassword: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(8)]]
  });

  ngOnInit(): void {
    const user = this.auth.currentUser();
    if (user) {
      this.profileForm.patchValue({
        firstName: user.firstName,
        lastName: user.lastName,
        phone: user.phone ?? ''
      });
    }
  }

  saveProfile(): void {
    if (this.profileForm.invalid) {
      this.profileForm.markAllAsTouched();
      return;
    }
    this.savingProfile.set(true);
    this.auth.updateProfile(this.profileForm.getRawValue()).subscribe({
      next: () => {
        this.savingProfile.set(false);
        this.toast.success('Profil mis à jour avec succès.');
      },
      error: (err) => {
        this.savingProfile.set(false);
        this.toast.error(extractApiError(err, "Nous n'avons pas pu enregistrer vos modifications."));
      }
    });
  }

  changePassword(): void {
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    this.savingPassword.set(true);
    const { currentPassword, newPassword } = this.passwordForm.getRawValue();
    this.auth.changePassword(currentPassword, newPassword).subscribe({
      next: (res) => {
        this.savingPassword.set(false);
        this.passwordForm.reset();
        this.toast.success(res.message);
      },
      error: (err) => {
        this.savingPassword.set(false);
        this.toast.error(extractApiError(err, 'Impossible de modifier le mot de passe.'));
      }
    });
  }
}
