import { DOCUMENT, isPlatformBrowser } from '@angular/common';
import { Injectable, PLATFORM_ID, REQUEST, inject } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';
import { Observable, catchError, of } from 'rxjs';

export const SUPPORTED_LANGS = ['en', 'fr', 'tr'] as const;
export type AppLang = (typeof SUPPORTED_LANGS)[number];
export const DEFAULT_LANG: AppLang = 'en';

const STORAGE_KEY = 'lang';
const COOKIE_NAME = 'lang';
const COOKIE_MAX_AGE = 60 * 60 * 24 * 365;

/**
 * Picks the UI language the same way on the server and in the browser, so a server-rendered
 * page hydrates in the language it was rendered in:
 * ?lang= in the URL, then the saved choice (cookie, or local storage in the browser),
 * then the browser's languages (Accept-Language on the server), then English.
 */
@Injectable({ providedIn: 'root' })
export class LanguageService {
  private readonly document = inject(DOCUMENT);
  private readonly translate = inject(TranslateService);
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly request = inject(REQUEST, { optional: true });

  get current(): AppLang {
    return asLang(this.translate.currentLang) ?? DEFAULT_LANG;
  }

  /** Applies the starting language; call once at start-up. Completes when its texts are loaded. */
  init(): Observable<unknown> {
    const lang = this.resolveInitial();
    this.document.documentElement.lang = lang;
    return this.translate.use(lang).pipe(catchError(() => of(null)));
  }

  /** The user picked a language: switch and remember it. */
  use(lang: string): void {
    const supported = asLang(lang);
    if (!supported) {
      return;
    }
    this.apply(supported);
    this.remember(supported);
  }

  private apply(lang: AppLang): void {
    this.translate.use(lang);
    this.document.documentElement.lang = lang;
  }

  private remember(lang: AppLang): void {
    if (!this.isBrowser) {
      return;
    }
    try {
      localStorage.setItem(STORAGE_KEY, lang);
    } catch {
      // Storage disabled: the cookie below still keeps the choice.
    }
    this.document.cookie = `${COOKIE_NAME}=${lang}; path=/; max-age=${COOKIE_MAX_AGE}; SameSite=Lax`;
  }

  private resolveInitial(): AppLang {
    return asLang(this.queryLang())
      ?? asLang(this.cookieLang())
      ?? asLang(this.storedLang())
      ?? this.preferredLang()
      ?? DEFAULT_LANG;
  }

  private queryLang(): string | null {
    const url = this.isBrowser ? this.document.location?.href : this.request?.url;
    if (!url) {
      return null;
    }
    try {
      return new URL(url, 'http://localhost').searchParams.get('lang');
    } catch {
      return null;
    }
  }

  private cookieLang(): string | null {
    const cookies = this.isBrowser ? this.document.cookie : this.request?.headers.get('cookie');
    const match = (cookies ?? '').match(/(?:^|;\s*)lang=([a-z]{2})/);
    return match ? match[1] : null;
  }

  private storedLang(): string | null {
    if (!this.isBrowser) {
      return null;
    }
    try {
      return localStorage.getItem(STORAGE_KEY);
    } catch {
      return null;
    }
  }

  private preferredLang(): AppLang | null {
    const preferred = this.isBrowser
      ? [...(navigator.languages ?? [navigator.language])]
      : parseAcceptLanguage(this.request?.headers.get('accept-language'));
    for (const tag of preferred) {
      const lang = asLang(tag?.slice(0, 2).toLowerCase());
      if (lang) {
        return lang;
      }
    }
    return null;
  }
}

function asLang(value: string | null | undefined): AppLang | null {
  return value && (SUPPORTED_LANGS as readonly string[]).includes(value) ? (value as AppLang) : null;
}

/** "fr-FR,fr;q=0.9,en;q=0.8" -> ["fr-FR", "fr", "en"], highest quality first. */
function parseAcceptLanguage(header: string | null | undefined): string[] {
  if (!header) {
    return [];
  }
  return header
    .split(',')
    .map(part => {
      const [tag, ...params] = part.trim().split(';');
      const q = params.find(p => p.trim().startsWith('q='));
      return { tag: tag.trim(), q: q ? Number(q.trim().slice(2)) || 0 : 1 };
    })
    .filter(entry => entry.tag && entry.q > 0)
    .sort((a, b) => b.q - a.q)
    .map(entry => entry.tag);
}
