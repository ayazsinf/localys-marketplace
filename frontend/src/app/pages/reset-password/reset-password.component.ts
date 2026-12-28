import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from '../../service/auth.service';
import { AuthDialogService } from '../../service/auth-dialog.service';
import { passwordRules } from '../../shared/password-rules';

type ResetState = 'form' | 'done' | 'invalid';

/** Opened from the password reset email: /reset-password?token=... */
@Component({
  selector: 'app-reset-password',
  templateUrl: './reset-password.component.html',
  styleUrl: './reset-password.component.scss',
  standalone: false
})
export class ResetPasswordComponent {
  private readonly authService = inject(AuthService);
  private readonly authDialog = inject(AuthDialogService);
  private readonly router = inject(Router);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly token = inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';

  state: ResetState = this.token ? 'form' : 'invalid';
  password = '';
  confirm = '';
  /** Translation key of the error to show. */
  error = '';
  isSubmitting = false;

  get passwordRules() {
    return passwordRules(this.password);
  }

  get canSubmit(): boolean {
    return !this.isSubmitting && this.passwordRules.every(rule => rule.valid) && this.confirm.length > 0;
  }

  submit(): void {
    this.error = '';
    if (this.password !== this.confirm) {
      this.error = 'AUTH.ERR_PASSWORD_MISMATCH';
      return;
    }
    this.isSubmitting = true;
    this.authService.resetPassword(this.token, this.password).pipe(
      finalize(() => {
        this.isSubmitting = false;
        this.cdr.detectChanges();
      })
    ).subscribe({
      next: () => {
        // Keycloak ended every session; drop this browser's cookies too.
        if (this.authService.isAuthenticated) {
          this.authService.logout();
        }
        this.state = 'done';
      },
      error: error => {
        const code = error?.error?.code;
        if (code === 'INVALID_TOKEN') {
          this.state = 'invalid';
        } else if (code === 'VALIDATION_ERROR' || code === 'AUTH_PROVIDER_REJECTED') {
          this.error = 'AUTH.ERR_PASSWORD_RULES';
        } else if (error?.status === 429) {
          this.error = 'AUTH.ERR_TOO_MANY';
        } else {
          this.error = 'AUTH.ERR_GENERIC';
        }
      }
    });
  }

  signIn(): void {
    this.authDialog.openLogin().subscribe(authenticated => {
      if (authenticated) {
        this.router.navigateByUrl('/');
      }
    });
  }

  requestNewLink(): void {
    this.authDialog.openForgotPassword().subscribe();
  }
}
