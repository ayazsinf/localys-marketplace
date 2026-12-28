import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, PLATFORM_ID, inject, signal } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { catchError, map, of } from 'rxjs';
import { AuthService } from '../../service/auth.service';
import { BannerService, HomeBanner } from '../../service/banner.service';
import { CurrentUserService } from '../../service/current-user.service';
import { resolveImageUrl } from '../../shared/image-url';

const AUTOPLAY_MS = 6000;

/** The admin-managed image slider at the top of the home page. Renders nothing when there are no banners. */
@Component({
  selector: 'app-home-carousel',
  standalone: false,
  templateUrl: './home-carousel.component.html',
  styleUrl: './home-carousel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HomeCarouselComponent implements OnInit {
  private readonly bannerService = inject(BannerService);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly destroyRef = inject(DestroyRef);

  private readonly authService = inject(AuthService);
  private readonly currentUserService = inject(CurrentUserService);

  readonly banners = signal<HomeBanner[]>([]);
  readonly loaded = signal(false);
  readonly activeIndex = signal(0);
  /** Admins see where the slider goes even while no banner is live. */
  readonly isAdmin = toSignal(
    this.currentUserService.profile$.pipe(map(() => this.currentUserService.isAdmin)),
    { initialValue: false }
  );

  private paused = false;

  ngOnInit(): void {
    if (this.authService.isAuthenticated) {
      this.currentUserService.ensureLoaded();
    }
    this.bannerService.listLive()
      .pipe(
        catchError(() => of([] as HomeBanner[])),
        takeUntilDestroyed(this.destroyRef)
      )
      .subscribe(banners => {
        this.banners.set(banners);
        this.loaded.set(true);
      });

    if (!isPlatformBrowser(this.platformId)) {
      return;
    }
    const reduceMotion = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (!reduceMotion) {
      const timer = setInterval(() => {
        if (!this.paused && !document.hidden && this.banners().length > 1) {
          this.next();
        }
      }, AUTOPLAY_MS);
      this.destroyRef.onDestroy(() => clearInterval(timer));
    }
  }

  next(): void {
    this.activeIndex.update(index => (index + 1) % this.banners().length);
  }

  previous(): void {
    this.activeIndex.update(index => (index - 1 + this.banners().length) % this.banners().length);
  }

  goTo(index: number): void {
    this.activeIndex.set(index);
  }

  setPaused(paused: boolean): void {
    this.paused = paused;
  }

  imageUrl(banner: HomeBanner): string {
    return resolveImageUrl(banner.imageUrl);
  }

  /** Site paths are routed inside the app; full addresses open in a new tab. */
  isInternalLink(link: string): boolean {
    return link.startsWith('/') && !link.startsWith('//');
  }
}
