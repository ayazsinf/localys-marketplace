import { ApplicationConfig, TransferState, mergeApplicationConfig } from '@angular/core';
import { provideServerRendering, withRoutes } from '@angular/ssr';
import { TranslateLoader } from '@ngx-translate/core';
import { Observable, of } from 'rxjs';

import { appConfig } from './app.config';
import { serverRoutes } from './app.routes.server';
import { ɵHTTP_ROOT_INTERCEPTOR_FNS as HTTP_ROOT_INTERCEPTOR_FNS } from '@angular/common/http';
import { SERVER_API_ORIGIN, serverApiInterceptor } from './server-api.interceptor';
import { translationStateKey } from './translate-loader';
import en from '../assets/i18n/en.json';
import fr from '../assets/i18n/fr.json';
import tr from '../assets/i18n/tr.json';

const TRANSLATIONS: Record<string, Record<string, unknown>> = { en, fr, tr };

/** Translations are bundled into the server, and handed to the browser through the transfer state. */
class ServerTranslateLoader implements TranslateLoader {
  constructor(private readonly transferState: TransferState) {}

  getTranslation(lang: string): Observable<Record<string, unknown>> {
    const translations = TRANSLATIONS[lang] ?? TRANSLATIONS['en'];
    this.transferState.set(translationStateKey(lang), translations);
    // English is always loaded first as the fallback; when the page is in another language only
    // that one is sent along (every key exists in all three files).
    if (lang !== 'en') {
      this.transferState.remove(translationStateKey('en'));
    }
    return of(translations);
  }
}

const serverConfig: ApplicationConfig = {
  providers: [
    provideServerRendering(withRoutes(serverRoutes)),
    {
      provide: TranslateLoader,
      useFactory: (transferState: TransferState) => new ServerTranslateLoader(transferState),
      deps: [TransferState]
    },
    // Registered as a root interceptor so it runs after the HTTP transfer cache: responses are
    // then stored under the same relative URL (/api/...) the browser asks for, and reused there.
    { provide: HTTP_ROOT_INTERCEPTOR_FNS, useValue: serverApiInterceptor, multi: true },
    {
      provide: SERVER_API_ORIGIN,
      useFactory: () => process.env['API_INTERNAL_URL'] || 'http://localhost:8080'
    }
  ]
};

export const config = mergeApplicationConfig(appConfig, serverConfig);
