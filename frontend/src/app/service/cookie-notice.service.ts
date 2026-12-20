import { Injectable, PLATFORM_ID, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

const STORAGE_KEY = 'localys_cookie_notice';
/** Bump when the cookies in use change, so everyone sees the notice again. */
const NOTICE_VERSION = '1';

/**
 * The site only sets cookies that are strictly necessary (sign-in session, payment fraud checks),
 * which need no consent under the GDPR/ePrivacy rules; the notice informs users and records that
 * they saw it. If analytics or advertising cookies are ever added, this must become a real
 * consent choice (accept / refuse) given before those cookies are set.
 */
@Injectable({ providedIn: 'root' })
export class CookieNoticeService {
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  readonly visible = signal(this.isBrowser && !this.acknowledged());

  acknowledge(): void {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify({ version: NOTICE_VERSION, at: new Date().toISOString() }));
    } catch {
      // Private mode or storage disabled: just hide it for this visit.
    }
    this.visible.set(false);
  }

  reopen(): void {
    this.visible.set(true);
  }

  private acknowledged(): boolean {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      return !!raw && (JSON.parse(raw) as { version?: string }).version === NOTICE_VERSION;
    } catch {
      return false;
    }
  }
}
