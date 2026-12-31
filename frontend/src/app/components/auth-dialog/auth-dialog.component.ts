import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { AuthService } from '../../service/auth.service';
import { finalize } from 'rxjs';
import { passwordRules } from '../../shared/password-rules';
import { LEGAL_INFO } from '../../shared/legal-info';

export interface AuthDialogData {
  mode: 'login' | 'register' | 'forgot';
}

export type AuthDialogResult = 'authenticated' | undefined;

@Component({
  selector: 'app-auth-dialog',
  standalone: false,
  templateUrl: './auth-dialog.component.html',
  styleUrl: './auth-dialog.component.scss'
})
export class AuthDialogComponent {
  private readonly data = inject<AuthDialogData>(MAT_DIALOG_DATA);
  private readonly dialogRef = inject<MatDialogRef<AuthDialogComponent, AuthDialogResult>>(MatDialogRef);
  private readonly authService = inject(AuthService);
  private readonly cdr = inject(ChangeDetectorRef);

  mode: AuthDialogData['mode'];
  username = '';
  email = '';
  password = '';
  acceptTerms = false;
  identifier = '';
  /** Translation key of the error to show. */
  error = '';
  resetSent = false;
  isSubmitting = false;

  constructor() {
    this.mode = this.data.mode;
  }

  get isRegisterMode(): boolean {
    return this.mode === 'register';
  }

  get isForgotMode(): boolean {
    return this.mode === 'forgot';
  }

  get passwordRules() {
    return passwordRules(this.password);
  }

  get isPasswordValid(): boolean {
    return this.passwordRules.every(rule => rule.valid);
  }

  switchMode(mode: AuthDialogData['mode']): void {
    if (this.isSubmitting) {
      return;
    }
    this.mode = mode;
    this.error = '';
    this.resetSent = false;
    if (mode === 'forgot' && !this.identifier) {
      this.identifier = this.username.trim();
    }
  }

  submit(): void {
    if (this.isForgotMode) {
      this.requestReset();
      return;
    }
    this.error = '';
    if (!this.username || !this.password || (this.isRegisterMode && !this.email)) {
      this.error = 'AUTH.ERR_REQUIRED';
      return;
    }
    if (this.isRegisterMode && !this.isPasswordValid) {
      this.error = 'AUTH.ERR_PASSWORD_RULES';
      return;
    }
    if (this.isRegisterMode && !this.acceptTerms) {
      this.error = 'AUTH.ERR_ACCEPT_TERMS';
      return;
    }

    this.isSubmitting = true;
    const request$ = this.isRegisterMode
      ? this.authService.register({
          username: this.username.trim(),
          email: this.email.trim(),
          password: this.password,
          acceptTerms: this.acceptTerms,
          termsVersion: LEGAL_INFO.updated
        })
      : this.authService.login({
          username: this.username.trim(),
          password: this.password
        });

    request$.pipe(
      finalize(() => {
        this.isSubmitting = false;
        this.cdr.detectChanges();
      })
    ).subscribe({
      next: () => this.dialogRef.close('authenticated'),
      error: error => {
        this.error = this.resolveErrorKey(error);
        this.cdr.detectChanges();
      }
    });
  }

  private requestReset(): void {
    this.error = '';
    const identifier = this.identifier.trim();
    if (!identifier) {
      this.error = 'AUTH.ERR_REQUIRED';
      return;
    }
    this.isSubmitting = true;
    this.authService.forgotPassword(identifier).pipe(
      finalize(() => {
        this.isSubmitting = false;
        this.cdr.detectChanges();
      })
    ).subscribe({
      next: () => {
        this.resetSent = true;
      },
      error: error => {
        this.error = error?.status === 429 ? 'AUTH.ERR_TOO_MANY' : this.resolveErrorKey(error);
      }
    });
  }

  private resolveErrorKey(error: any): string {
    const code = error?.error?.code;
    // Field rules (username length, email format...) come back as a readable message; translate falls back to it.
    if (code === 'VALIDATION_ERROR' && error?.error?.message) {
      return error.error.message;
    }
    if (code === 'USER_ALREADY_EXISTS') {
      return 'AUTH.ERR_USER_EXISTS';
    }
    if (code === 'BAD_CREDENTIALS') {
      return 'AUTH.ERR_BAD_CREDENTIALS';
    }
    if (code === 'AUTH_PROVIDER_UNAVAILABLE') {
      return 'AUTH.ERR_PROVIDER_UNAVAILABLE';
    }
    if (error?.status === 429) {
      return 'AUTH.ERR_TOO_MANY';
    }
    if (error?.name === 'TimeoutError') {
      return 'AUTH.ERR_TIMEOUT';
    }
    if (this.isForgotMode) {
      return 'AUTH.ERR_GENERIC';
    }
    return this.isRegisterMode ? 'AUTH.ERR_REGISTER_FAILED' : 'AUTH.ERR_BAD_CREDENTIALS';
  }
}
