import { Component } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { map, tap } from 'rxjs';
import { SeoService } from '../../service/seo.service';
import { LEGAL_INFO } from '../../shared/legal-info';

interface LegalPage {
  /** Translation namespace under LEGAL. */
  key: 'TERMS' | 'PRIVACY' | 'NOTICE' | 'COOKIES';
  sections: string[];
}

const PAGES: Record<string, LegalPage> = {
  terms: {
    key: 'TERMS',
    sections: ['ABOUT', 'ACCOUNT', 'LISTINGS', 'PROHIBITED', 'PROFESSIONALS', 'TRANSACTIONS', 'PAYMENTS',
      'REFUNDS', 'RANKING', 'REVIEWS', 'MESSAGING', 'MODERATION', 'LIABILITY', 'CLOSING', 'LAW']
  },
  privacy: {
    key: 'PRIVACY',
    sections: ['CONTROLLER', 'DATA', 'PURPOSES', 'RECIPIENTS', 'RETENTION', 'RIGHTS', 'COOKIES', 'TRANSFERS', 'SECURITY']
  },
  cookies: {
    key: 'COOKIES',
    sections: ['WHAT', 'LIST', 'THIRD_PARTY', 'MANAGE', 'CHANGES']
  },
  'legal-notice': {
    key: 'NOTICE',
    sections: ['PUBLISHER', 'HOST', 'IP', 'CONTACT']
  }
};

/** Terms of use, privacy policy, cookie policy and legal notice; the text lives in the translation files. */
@Component({
  selector: 'app-legal',
  templateUrl: './legal.component.html',
  styleUrl: './legal.component.scss',
  standalone: false
})
export class LegalComponent {
  readonly info = LEGAL_INFO;
  readonly page$ = this.route.paramMap.pipe(
    map(params => PAGES[params.get('page') ?? ''] ?? PAGES['terms']),
    tap(page => this.seo.setPage({
      title: this.translate.instant(`LEGAL.${page.key}_TITLE`),
      description: this.translate.instant(`LEGAL.${page.key}.INTRO`, this.info)
    }))
  );

  constructor(
    private readonly route: ActivatedRoute,
    private readonly seo: SeoService,
    private readonly translate: TranslateService
  ) {}

  anchor(section: string): string {
    return section.toLowerCase();
  }
}
