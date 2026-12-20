import { HttpClient } from '@angular/common/http';
import { StateKey, TransferState, makeStateKey } from '@angular/core';
import { TranslateLoader } from '@ngx-translate/core';
import { Observable, of } from 'rxjs';

export function translationStateKey(lang: string): StateKey<Record<string, unknown>> {
  return makeStateKey<Record<string, unknown>>(`i18n-${lang}`);
}

/**
 * Loads /assets/i18n/<lang>.json. A server-rendered page carries the translations it used in
 * its transfer state, so the browser starts with them instead of showing raw keys while it
 * downloads the file again.
 */
export class AssetsTranslateLoader implements TranslateLoader {
  constructor(private http: HttpClient, private transferState?: TransferState) {}

  getTranslation(lang: string): Observable<any> {
    const key = translationStateKey(lang);
    const transferred = this.transferState?.get(key, null);
    if (transferred) {
      this.transferState?.remove(key);
      return of(transferred);
    }
    return this.http.get(`/assets/i18n/${lang}.json`);
  }
}
