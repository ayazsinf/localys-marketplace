import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from './service/auth.service';

const ACCOUNT_STATES: Record<string, string> = {
  ACCOUNT_SUSPENDED: 'suspended',
  ACCOUNT_DELETED: 'closed'
};

export const httpAuthInterceptor: HttpInterceptorFn = (req, next) => {
  const authService = inject(AuthService);
  const router = inject(Router);

  req = req.clone({ withCredentials: true });

  return next(req).pipe(
    catchError(err => {
      // The account was suspended or closed while signed in: retrying or refreshing cannot help.
      const accountState = err?.status === 403 ? ACCOUNT_STATES[err?.error?.code as string] : undefined;
      if (accountState) {
        authService.logout();
        void router.navigate(['/account-status'], { queryParams: { state: accountState } });
        return throwError(() => err);
      }

      if (err?.status !== 401 || isAuthRequest(req.url)) {
        if (err?.status === 401) {
          authService.clearSession();
        }
        return throwError(() => err);
      }

      return authService.refreshAccess().pipe(
        switchMap(() => next(req)),
        catchError(refreshError => {
          authService.clearSession();
          return throwError(() => refreshError);
        })
      );
    })
  );
};

function isAuthRequest(url: string): boolean {
  return url.includes('/auth/login')
    || url.includes('/auth/register')
    || url.includes('/auth/refresh')
    || url.includes('/auth/logout');
}
