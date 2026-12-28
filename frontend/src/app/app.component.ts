import { Component, DestroyRef, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRouteSnapshot, NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { filter, merge } from 'rxjs';
import { CommonModule } from '@angular/common';
import { AppModule } from './app.module';
import { LoadingService } from './service/loading.service';
import { SeoService } from './service/seo.service';

/** Route data: translation keys for the page's tags. Routes without it are kept out of search results. */
interface RouteSeo {
  title?: string;
  description?: string;
  /** The page sets its own tags once its content is loaded (listings, profiles, legal pages). */
  manual?: boolean;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, RouterOutlet, AppModule],
  template: `
    <app-navbar></app-navbar>
    <app-verify-email-banner></app-verify-email-banner>
    <div class="global-loader" *ngIf="loading$ | async" aria-live="polite" aria-busy="true">
      <div class="spinner" role="status" [attr.aria-label]="'COMMON.LOADING' | translate"></div>
    </div>
    <router-outlet></router-outlet>
    <app-site-footer></app-site-footer>
    <app-cookie-banner></app-cookie-banner>
  `,
  styles: [`
    .global-loader {
      position: fixed;
      inset: 0;
      background: rgba(255, 255, 255, 0.6);
      display: flex;
      align-items: center;
      justify-content: center;
      z-index: 9999;
      backdrop-filter: blur(1px);
    }
    .spinner {
      width: 48px;
      height: 48px;
      border: 4px solid #e0e0e0;
      border-top-color: #111;
      border-radius: 50%;
      animation: spin 0.9s linear infinite;
    }
    @keyframes spin {
      to {
        transform: rotate(360deg);
      }
    }
  `]
})
export class AppComponent {
  readonly loading$ = this.loadingService.loading$;

  private readonly router = inject(Router);
  private readonly translate = inject(TranslateService);
  private readonly seo = inject(SeoService);

  constructor(private readonly loadingService: LoadingService) {
    merge(this.router.events.pipe(filter(event => event instanceof NavigationEnd)), this.translate.onLangChange)
      .pipe(takeUntilDestroyed(inject(DestroyRef)))
      .subscribe(() => this.applyRouteSeo());
  }

  private applyRouteSeo(): void {
    let route: ActivatedRouteSnapshot = this.router.routerState.snapshot.root;
    while (route.firstChild) {
      route = route.firstChild;
    }
    const seo = route.data['seo'] as RouteSeo | undefined;
    if (seo?.manual) {
      return;
    }
    this.seo.setPage({
      title: seo?.title ? this.translate.instant(seo.title) : undefined,
      description: seo?.description ? this.translate.instant(seo.description) : undefined,
      noindex: !seo
    });
  }
}
