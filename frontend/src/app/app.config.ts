import { APP_INITIALIZER, ApplicationConfig, TransferState, importProvidersFrom, isDevMode } from '@angular/core';
import { provideServiceWorker } from '@angular/service-worker';
import { HttpClient, provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import { provideClientHydration, withEventReplay, withHttpTransferCacheOptions } from '@angular/platform-browser';
import { provideRouter, withInMemoryScrolling } from '@angular/router';
import { TranslateLoader, TranslateModule } from '@ngx-translate/core';
import { firstValueFrom } from 'rxjs';

import { routes } from './app.routes';
import { AssetsTranslateLoader } from './translate-loader';
import { httpAuthInterceptor } from './auth.interceptor';
import { loadingInterceptor } from './loading.interceptor';
import { AuthService } from './service/auth.service';
import { LanguageService } from './service/language.service';

export function createTranslateLoader(http: HttpClient, transferState: TransferState) {
  return new AssetsTranslateLoader(http, transferState);
}

export function initializeAuth(authService: AuthService) {
  return () => firstValueFrom(authService.initialize());
}

/** Loads the starting language before the first render, so pages never show raw keys. */
export function initializeLanguage(languageService: LanguageService) {
  return () => firstValueFrom(languageService.init());
}

export const appConfig: ApplicationConfig = {
  providers: [
    provideRouter(routes, withInMemoryScrolling({ anchorScrolling: 'enabled' })),
    provideHttpClient(
      withFetch(),
      withInterceptors([loadingInterceptor, httpAuthInterceptor])
    ),
    // The browser takes over the server-rendered page instead of rebuilding it, and reuses the
    // public GET responses the server already fetched.
    provideClientHydration(
      withEventReplay(),
      withHttpTransferCacheOptions({ includePostRequests: false })
    ),
    {
      provide: APP_INITIALIZER,
      useFactory: initializeAuth,
      deps: [AuthService],
      multi: true
    },
    {
      provide: APP_INITIALIZER,
      useFactory: initializeLanguage,
      deps: [LanguageService],
      multi: true
    },
    // Installable app (PWA) and web push. Production builds only; registered once the page is idle.
    provideServiceWorker('ngsw-worker.js', {
      enabled: !isDevMode(),
      registrationStrategy: 'registerWhenStable:30000'
    }),
    importProvidersFrom(
      TranslateModule.forRoot({
        loader: {
          provide: TranslateLoader,
          useFactory: createTranslateLoader,
          deps: [HttpClient, TransferState]
        },
        defaultLanguage: 'en'
      })
    )
  ]
};
