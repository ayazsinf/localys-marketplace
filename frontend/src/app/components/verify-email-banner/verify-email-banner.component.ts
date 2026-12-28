import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { combineLatest, map } from 'rxjs';
import { AuthService } from '../../service/auth.service';

/** A thin reminder under the navbar while the signed-in user's email address is unconfirmed. */
@Component({
  selector: 'app-verify-email-banner',
  standalone: false,
  template: `
    <div class="verify-banner" *ngIf="visible$ | async" role="status">
      <span class="material-icons" aria-hidden="true">mark_email_unread</span>
      <span class="text">{{ (sent ? 'AUTH.VERIFY_RESENT' : 'AUTH.VERIFY_BANNER') | translate }}</span>
      <button type="button" *ngIf="!sent" [disabled]="sending" (click)="resend()">
        {{ 'AUTH.VERIFY_RESEND' | translate }}
      </button>
      <span class="error" *ngIf="error">{{ error | translate }}</span>
    </div>
  `,
  styles: [`
    .verify-banner {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: center;
      gap: 10px;
      padding: 8px 16px;
      background: #fffaeb;
      border-bottom: 1px solid #fedf89;
      color: #7a2e0e;
      font-size: 0.9rem;
    }
    .material-icons {
      font-size: 20px;
    }
    button {
      border: 1px solid #b54708;
      border-radius: 999px;
      padding: 4px 12px;
      background: transparent;
      color: #b54708;
      font: inherit;
      font-weight: 600;
      cursor: pointer;
    }
    button:disabled {
      opacity: 0.6;
      cursor: default;
    }
    .error {
      color: #b42318;
    }
  `]
})
export class VerifyEmailBannerComponent {
  private readonly authService = inject(AuthService);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly visible$ = combineLatest([this.authService.authState$, this.authService.emailVerified$]).pipe(
    map(([authenticated, verified]) => authenticated && !verified)
  );

  sent = false;
  sending = false;
  error = '';

  resend(): void {
    this.sending = true;
    this.error = '';
    this.authService.resendVerificationEmail().subscribe({
      next: () => {
        this.sent = true;
        this.sending = false;
        this.cdr.detectChanges();
      },
      error: error => {
        this.sending = false;
        const code = error?.error?.code;
        if (code === 'EMAIL_ALREADY_VERIFIED') {
          this.authService.refreshSession().subscribe();
        } else {
          this.error = error?.status === 429 ? 'AUTH.ERR_TOO_MANY' : 'AUTH.ERR_GENERIC';
        }
        this.cdr.detectChanges();
      }
    });
  }
}
