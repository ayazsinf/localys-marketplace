import { Component } from '@angular/core';
import { CookieNoticeService } from '../../service/cookie-notice.service';

@Component({
  selector: 'app-cookie-banner',
  standalone: false,
  template: `
    <div class="cookie-banner" *ngIf="notice.visible()" role="region" [attr.aria-label]="'COOKIES.TITLE' | translate">
      <span class="material-icons" aria-hidden="true">cookie</span>
      <p>
        <strong>{{ 'COOKIES.TITLE' | translate }}</strong>
        {{ 'COOKIES.TEXT' | translate }}
        <a routerLink="/legal/privacy" fragment="cookies">{{ 'COOKIES.MORE' | translate }}</a>
      </p>
      <button type="button" (click)="notice.acknowledge()">{{ 'COOKIES.OK' | translate }}</button>
    </div>
  `,
  styles: [`
    .cookie-banner {
      position: fixed;
      left: 16px;
      right: 16px;
      bottom: 16px;
      z-index: 9000;
      max-width: 760px;
      margin: 0 auto;
      display: flex;
      align-items: center;
      gap: 14px;
      padding: 14px 18px;
      background: #111827;
      color: #f9fafb;
      border-radius: 14px;
      box-shadow: 0 16px 40px rgba(15, 23, 42, 0.3);
      font-size: 14px;
      line-height: 1.5;
    }
    p {
      margin: 0;
      flex: 1;
    }
    a {
      color: #93c5fd;
    }
    button {
      flex-shrink: 0;
      border: 0;
      border-radius: 999px;
      padding: 9px 18px;
      background: #ffffff;
      color: #111827;
      font-weight: 600;
      cursor: pointer;
    }
    @media (max-width: 600px) {
      .cookie-banner {
        flex-direction: column;
        align-items: stretch;
        text-align: left;
      }
      .material-icons {
        display: none;
      }
    }
  `]
})
export class CookieBannerComponent {
  constructor(public readonly notice: CookieNoticeService) {}
}
