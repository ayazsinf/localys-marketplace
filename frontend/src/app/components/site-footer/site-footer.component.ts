import { Component } from '@angular/core';
import { CookieNoticeService } from '../../service/cookie-notice.service';

@Component({
  selector: 'app-site-footer',
  standalone: false,
  template: `
    <footer class="site-footer">
      <nav>
        <a routerLink="/about">{{ 'FOOTER.ABOUT' | translate }}</a>
        <a routerLink="/contact">{{ 'FOOTER.CONTACT' | translate }}</a>
        <a routerLink="/legal/terms">{{ 'LEGAL.TERMS_TITLE' | translate }}</a>
        <a routerLink="/legal/privacy">{{ 'LEGAL.PRIVACY_TITLE' | translate }}</a>
        <a routerLink="/legal/cookies">{{ 'LEGAL.COOKIES_TITLE' | translate }}</a>
        <a routerLink="/legal/legal-notice">{{ 'LEGAL.NOTICE_TITLE' | translate }}</a>
        <button type="button" (click)="cookieNotice.reopen()">{{ 'FOOTER.COOKIES' | translate }}</button>
      </nav>
      <p>© {{ year }} Localys</p>
    </footer>
  `,
  styles: [`
    .site-footer {
      margin-top: 48px;
      padding: 24px 16px 32px;
      border-top: 1px solid #e5e7eb;
      text-align: center;
      font-size: 14px;
      color: #6b7280;
    }
    nav {
      display: flex;
      flex-wrap: wrap;
      justify-content: center;
      gap: 8px 20px;
      margin-bottom: 10px;
    }
    a, button {
      color: #374151;
      text-decoration: none;
      background: none;
      border: 0;
      padding: 0;
      font: inherit;
      cursor: pointer;
    }
    a:hover, button:hover {
      text-decoration: underline;
    }
    p {
      margin: 0;
    }
  `]
})
export class SiteFooterComponent {
  readonly year = new Date().getFullYear();

  constructor(public readonly cookieNotice: CookieNoticeService) {}
}
