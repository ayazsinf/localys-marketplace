import { ChangeDetectorRef, Component, OnInit, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { switchMap } from 'rxjs';
import { AuthService } from '../../service/auth.service';

type VerifyState = 'working' | 'done' | 'invalid' | 'taken' | 'error';

/** Opened from the confirmation email: /verify-email?token=... */
@Component({
  selector: 'app-verify-email',
  templateUrl: './verify-email.component.html',
  styleUrl: '../account-status/account-status.component.scss',
  standalone: false
})
export class VerifyEmailComponent implements OnInit {
  private readonly authService = inject(AuthService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly token = inject(ActivatedRoute).snapshot.queryParamMap.get('token') ?? '';

  state: VerifyState = 'working';

  ngOnInit(): void {
    if (!this.isBrowser) {
      return;
    }
    if (!this.token) {
      this.state = 'invalid';
      return;
    }
    this.authService.verifyEmail(this.token).subscribe({
      next: () => {
        this.state = 'done';
        this.cdr.detectChanges();
        // The current access token still says "unverified": fetch a fresh one so the banner goes away.
        if (this.authService.isAuthenticated) {
          this.authService.refreshAccess()
            .pipe(switchMap(() => this.authService.refreshSession()))
            .subscribe({ error: () => {} });
        }
      },
      error: error => {
        const code = error?.error?.code;
        this.state = code === 'INVALID_TOKEN' ? 'invalid' : code === 'USER_ALREADY_EXISTS' ? 'taken' : 'error';
        this.cdr.detectChanges();
      }
    });
  }
}
