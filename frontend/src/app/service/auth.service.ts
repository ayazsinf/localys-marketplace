import { HttpClient } from '@angular/common/http';
import { Injectable, PLATFORM_ID, inject } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { BehaviorSubject, Observable, catchError, finalize, map, of, shareReplay, tap, timeout } from 'rxjs';
import { environment } from '../../environments/environment';

export interface LoginRequest {
  username: string;
  password: string;
}

export interface AuthResponse {
  username?: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
  acceptTerms: boolean;
  /** Version of the terms shown on the form, kept with the acceptance. */
  termsVersion: string;
}

interface SessionUser {
  username: string | null;
  emailVerified?: boolean;
}

@Injectable({
  providedIn: 'root'
})
export class AuthService {
  private readonly authBaseUrl = resolveAuthBaseUrl();
  private readonly authenticatedSubject = new BehaviorSubject<boolean>(false);
  private readonly usernameSubject = new BehaviorSubject<string | null>(null);
  // True until the profile says otherwise, so the confirmation banner never flashes for visitors.
  private readonly emailVerifiedSubject = new BehaviorSubject<boolean>(true);

  readonly authState$ = this.authenticatedSubject.asObservable();
  readonly emailVerified$ = this.emailVerifiedSubject.asObservable();
  private refreshInFlight: Observable<boolean> | null = null;
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));

  constructor(private readonly http: HttpClient) {}

  initialize(): Observable<boolean> {
    // Server-side rendering is anonymous: public pages only, no session cookies forwarded.
    if (!this.isBrowser) {
      return of(false);
    }
    return this.refreshSession();
  }

  login(payload: LoginRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.authBaseUrl}/login`, payload).pipe(
      timeout(12000),
      tap(response => this.setAuthenticated(response.username ?? payload.username)),
      tap(() => this.refreshSession().subscribe())
    );
  }

  register(payload: RegisterRequest): Observable<AuthResponse> {
    return this.http.post<AuthResponse>(`${this.authBaseUrl}/register`, payload).pipe(
      timeout(12000),
      tap(response => this.setAuthenticated(response.username ?? payload.username)),
      tap(() => this.refreshSession().subscribe())
    );
  }

  /** Emails a reset link; the answer is the same whether or not the account exists. */
  forgotPassword(identifier: string): Observable<void> {
    return this.http.post<void>(`${this.authBaseUrl}/password/forgot`, { identifier }).pipe(timeout(12000));
  }

  resetPassword(token: string, password: string): Observable<void> {
    return this.http.post<void>(`${this.authBaseUrl}/password/reset`, { token, password }).pipe(timeout(12000));
  }

  verifyEmail(token: string): Observable<void> {
    return this.http.post<void>(`${this.authBaseUrl}/email/verify`, { token }).pipe(timeout(12000));
  }

  resendVerificationEmail(): Observable<void> {
    return this.http.post<void>(`${environment.apiUrl}/users/me/verification-email`, {});
  }

  logout(): void {
    this.clearSession();
    this.http.post<void>(`${this.authBaseUrl}/logout`, {}).subscribe({
      error: () => {}
    });
  }

  /** Concurrent 401s share one refresh call instead of racing each other with the same refresh token. */
  refreshAccess(): Observable<boolean> {
    if (!this.refreshInFlight) {
      this.refreshInFlight = this.http.post<void>(`${this.authBaseUrl}/refresh`, {}).pipe(
        map(() => true),
        finalize(() => {
          this.refreshInFlight = null;
        }),
        shareReplay({ bufferSize: 1, refCount: false })
      );
    }
    return this.refreshInFlight;
  }

  clearSession(): void {
    this.authenticatedSubject.next(false);
    this.usernameSubject.next(null);
    this.emailVerifiedSubject.next(true);
  }

  refreshSession(): Observable<boolean> {
    return this.http.get<SessionUser>(`${environment.apiUrl}/users/me`).pipe(
      tap(user => {
        this.setAuthenticated(user.username);
        this.emailVerifiedSubject.next(user.emailVerified !== false);
      }),
      map(() => true),
      catchError(() => {
        this.clearSession();
        return of(false);
      })
    );
  }

  get username(): string | null {
    return this.usernameSubject.value;
  }

  get isAuthenticated(): boolean {
    return this.authenticatedSubject.value;
  }

  private setAuthenticated(username: string | null | undefined): void {
    this.usernameSubject.next(username ?? null);
    this.authenticatedSubject.next(true);
  }
}

function resolveAuthBaseUrl(): string {
  if (environment.apiUrl.endsWith('/api')) {
    return `${environment.apiUrl.slice(0, -4)}/auth`;
  }
  return `${environment.apiUrl}/auth`;
}
