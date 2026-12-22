import { Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { SessionStore } from '../../core/auth/session.store';
import { normalizeHttpError } from '../../core/api/error-normalizer';

function passwordsMatch(form: AbstractControl): ValidationErrors | null {
  return form.get('password')?.value === form.get('confirmation')?.value ? null : { mismatch: true };
}

@Component({
  selector: 'app-reset-password',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './reset-password.html',
  styleUrl: './login.scss'
})
export class ResetPasswordComponent {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);
  private readonly sessionStore = inject(SessionStore);
  private readonly router = inject(Router);

  private readonly token = inject(ActivatedRoute).snapshot.queryParamMap.get('token');

  readonly canReset = signal(!!this.token);
  readonly isLoading = signal(false);
  readonly errorMessage = signal<string | null>(
    this.token ? null : 'El enlace está incompleto. Pedí uno nuevo para continuar.'
  );

  readonly resetForm = this.fb.nonNullable.group(
    {
      password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
      confirmation: ['', [Validators.required]]
    },
    { validators: passwordsMatch }
  );

  isPasswordInvalid(): boolean {
    const { password } = this.resetForm.controls;
    return password.invalid && (password.dirty || password.touched);
  }

  isMismatchVisible(): boolean {
    const { confirmation } = this.resetForm.controls;
    return this.resetForm.hasError('mismatch') && (confirmation.dirty || confirmation.touched);
  }

  onSubmit() {
    if (this.resetForm.invalid || !this.token) return;

    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.authService.resetPassword(this.token, this.resetForm.getRawValue().password).subscribe({
      next: () => {
        this.isLoading.set(false);
        // An open session belongs to the old password, and /login only admits guests.
        this.sessionStore.clearSession();
        this.router.navigate(['/login'], { queryParams: { reset: 'true' }, replaceUrl: true });
      },
      error: err => {
        this.isLoading.set(false);
        const normalized = normalizeHttpError(err);
        if (normalized.code === 'INVALID_PASSWORD_RESET_TOKEN') {
          this.canReset.set(false);
          this.errorMessage.set('El enlace venció o ya se usó. Pedí uno nuevo para continuar.');
        } else {
          this.errorMessage.set(normalized.message);
        }
      }
    });
  }
}
