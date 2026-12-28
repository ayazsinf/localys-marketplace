import { AfterViewInit, ChangeDetectorRef, Component, DestroyRef, OnDestroy, OnInit, PLATFORM_ID, inject } from '@angular/core';
import { Location, isPlatformBrowser } from '@angular/common';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslateService } from '@ngx-translate/core';
import { resolveImageUrl } from '../../shared/image-url';
import { ActivatedRoute, ParamMap, Router } from '@angular/router';
import { AuthService } from '../../service/auth.service';
import { CartService } from '../../service/cart.service';
import { CurrentUserService } from '../../service/current-user.service';
import { MessagingService } from '../../service/messaging.service';
import { ProductDetail, ProductService } from '../../service/product.service';
import type * as Leaflet from 'leaflet';
import { loadLeaflet } from '../../shared/leaflet-loader';
import { SeoService, slugify } from '../../service/seo.service';
import { Product } from '../../modules/product.model';
import { AuthDialogService } from '../../service/auth-dialog.service';
import { REPORT_REASONS, ReportReason, ReportService } from '../../service/report.service';
import { MIN_OFFER_RATIO, Offer, OfferService } from '../../service/offer.service';

@Component({
  selector: 'app-product-detail',
  templateUrl: './product-detail.component.html',
  styleUrl: './product-detail.component.scss',
  standalone: false
})
export class ProductDetailComponent implements OnInit, OnDestroy, AfterViewInit {
  product: ProductDetail | null = null;
  selectedImage: string | null = null;
  readonly reportReasons = REPORT_REASONS;
  reportReason: ReportReason = 'SCAM';
  reportDetails = '';
  isReportOpen = false;
  isReporting = false;
  reportSent = false;
  reportError = '';
  myOffer: Offer | null = null;
  isOfferFormOpen = false;
  isOfferBusy = false;
  offerAmount = 0;
  offerError = '';
  contactError = '';
  private map: Leaflet.Map | null = null;
  private destroyed = false;
  private readonly isBrowser = isPlatformBrowser(inject(PLATFORM_ID));
  private readonly destroyRef = inject(DestroyRef);
  private readonly location = inject(Location);
  private readonly seo = inject(SeoService);
  private readonly translate = inject(TranslateService);
  private mapObserver: ResizeObserver | null = null;
  private viewReady = false;

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private productService: ProductService,
    private messagingService: MessagingService,
    private authService: AuthService,
    private authDialogService: AuthDialogService,
    private cartService: CartService,
    private reportService: ReportService,
    private offerService: OfferService,
    private currentUserService: CurrentUserService,
    private cdr: ChangeDetectorRef
  ) {}

  ngOnInit(): void {
    if (this.authService.isAuthenticated) {
      this.currentUserService.ensureLoaded();
    }
    // Also reacts to moving from one listing to another (similar listings, links in messages).
    this.route.paramMap
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(params => this.load(params));
  }

  private load(params: ParamMap): void {
    const id = Number(params.get('id'));
    if (!Number.isInteger(id) || id <= 0) {
      this.router.navigate(['/']);
      return;
    }
    if (this.product?.id === id) {
      return;
    }

    this.productService.getProductDetail(id).subscribe({
      next: product => {
        this.product = product;
        this.selectedImage = product.imageUrls?.[0] ?? null;
        this.applySeo(product);
        if (this.fixSlug(product, params.get('slug'))) {
          return;
        }
        this.cdr.detectChanges();
        this.tryInitMap();
        if (this.isBrowser) {
          this.loadMyOffer(product.id);
          this.productService.recordView(product.id).subscribe({ error: () => {} });
        }
      },
      error: () => {
        this.router.navigate(['/']);
      }
    });
  }

  /** The canonical address is /products/:id/:slug; returns true when the server redirects to it. */
  private fixSlug(product: ProductDetail, currentSlug: string | null): boolean {
    const slug = slugify(product.name);
    if (!slug || currentSlug === slug) {
      return false;
    }
    if (this.isBrowser) {
      // Just correct the address bar: the page is already showing the right listing.
      const query = this.router.url.includes('?') ? this.router.url.slice(this.router.url.indexOf('?')) : '';
      this.location.replaceState(`/products/${product.id}/${slug}${query}`);
      return false;
    }
    // On the server a navigation turns into an HTTP redirect to the canonical address.
    this.router.navigate(['/products', product.id, slug], { replaceUrl: true, queryParamsHandling: 'preserve' });
    return true;
  }

  private applySeo(product: ProductDetail): void {
    const price = formatPrice(product.price, product.currency, this.translate.currentLang);
    const place = product.locationText ? ` · ${product.locationText}` : '';
    const description = product.description?.trim()
      ? `${price}${place} – ${product.description}`
      : this.translate.instant('SEO.PRODUCT_DESCRIPTION', { name: product.name, price, place });
    const image = product.imageUrls?.[0] ? this.seo.absolute(resolveImageUrl(product.imageUrls[0])) : null;
    const path = `/products/${product.id}/${slugify(product.name) || 'listing'}`;
    this.seo.setPage({
      title: `${product.name} – ${price}`,
      description,
      image,
      type: 'product',
      path,
      jsonLd: {
        '@context': 'https://schema.org',
        '@type': 'Product',
        name: product.name,
        description: product.description || undefined,
        image: (product.imageUrls ?? []).slice(0, 5).map(url => this.seo.absolute(resolveImageUrl(url))),
        sku: product.sku || undefined,
        brand: product.brand ? { '@type': 'Brand', name: product.brand } : undefined,
        itemCondition: product.condition === 'NEW'
          ? 'https://schema.org/NewCondition'
          : product.condition === 'FOR_PARTS' ? 'https://schema.org/DamagedCondition' : 'https://schema.org/UsedCondition',
        offers: {
          '@type': 'Offer',
          url: this.seo.absolute(path),
          price: product.price,
          priceCurrency: product.currency || 'EUR',
          availability: product.active && product.stockQty > 0 && !product.sellerAway
            ? 'https://schema.org/InStock'
            : 'https://schema.org/OutOfStock',
          seller: { '@type': 'Person', name: this.sellerName || undefined }
        }
      }
    });
  }

  ngAfterViewInit(): void {
    this.viewReady = true;
    this.tryInitMap();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.destroyMap();
  }

  get sellerName(): string {
    return this.product?.vendorShopName || this.product?.vendorDisplayName || '';
  }

  get sellerInitial(): string {
    return (this.sellerName.trim()[0] ?? '?').toUpperCase();
  }

  /** Offers more than 25% under the asking price are refused (same rule as the backend). */
  get minimumOffer(): number {
    // toFixed strips float noise (e.g. 7500.0000001) before rounding up to the cent.
    return this.product ? Math.ceil(Number((this.product.price * MIN_OFFER_RATIO * 100).toFixed(6))) / 100 : 0;
  }

  openOfferForm(): void {
    if (!this.authService.isAuthenticated) {
      this.authDialogService.openLogin().subscribe();
      return;
    }
    this.offerError = '';
    // Suggest a typical first offer, 10% under the asking price.
    this.offerAmount = this.product ? Math.floor(this.product.price * 0.9 * 100) / 100 : 0;
    this.isOfferFormOpen = true;
  }

  submitOffer(): void {
    if (!this.product || this.isOfferBusy) {
      return;
    }
    this.isOfferBusy = true;
    this.offerError = '';
    this.offerService.make(this.product.id, Number(this.offerAmount)).subscribe({
      next: offer => {
        this.myOffer = offer;
        this.isOfferBusy = false;
        this.isOfferFormOpen = false;
        this.cdr.detectChanges();
      },
      error: err => {
        this.isOfferBusy = false;
        const code = err?.error?.code;
        this.offerError = code === 'INVALID_OFFER_AMOUNT' ? 'OFFERS.ERROR_AMOUNT'
          : code === 'USER_BLOCKED' ? 'BLOCK.CANNOT_CONTACT'
          : 'OFFERS.ERROR_SEND';
        this.cdr.detectChanges();
      }
    });
  }

  buyWithOffer(): void {
    if (!this.myOffer || !this.product || this.isOfferBusy) {
      return;
    }
    this.isOfferBusy = true;
    const productId = this.product.id;
    this.offerService.addToCart(this.myOffer.id).subscribe({
      next: () => {
        this.cartService.refresh().subscribe();
        this.router.navigate(['/checkout'], { queryParams: { items: productId } });
      },
      error: () => {
        this.isOfferBusy = false;
        this.offerError = 'OFFERS.ERROR_BUY';
        this.cdr.detectChanges();
      }
    });
  }

  private loadMyOffer(productId: number): void {
    if (!this.authService.isAuthenticated) {
      return;
    }
    this.offerService.mine(productId).subscribe({
      next: offer => {
        this.myOffer = offer;
        this.cdr.detectChanges();
      },
      error: () => this.myOffer = null
    });
  }

  openReport(): void {
    if (!this.authService.isAuthenticated) {
      this.authDialogService.openLogin().subscribe();
      return;
    }
    this.reportError = '';
    this.isReportOpen = true;
  }

  submitReport(): void {
    if (!this.product || this.isReporting) {
      return;
    }
    this.isReporting = true;
    this.reportError = '';
    this.reportService.reportListing(this.product.id, this.reportReason, this.reportDetails.trim()).subscribe({
      next: () => this.finishReport(),
      error: err => {
        this.isReporting = false;
        if (err?.error?.code === 'ALREADY_REPORTED') {
          this.finishReport();
          return;
        }
        this.reportError = 'REPORT.ERROR';
        this.cdr.detectChanges();
      }
    });
  }

  private finishReport(): void {
    this.isReporting = false;
    this.isReportOpen = false;
    this.reportSent = true;
    this.cdr.detectChanges();
  }

  selectImage(url: string): void {
    this.selectedImage = url;
  }

  messageSeller(): void {
    if (!this.product?.vendorUserId) {
      return;
    }
    if (!this.authService.isAuthenticated) {
      this.authDialogService.openLogin().subscribe();
      return;
    }
    this.contactError = '';
    this.messagingService.createConversationWith(this.product.vendorUserId, this.product.id).subscribe({
      next: conversation => {
        this.router.navigate(['/messages'], { queryParams: { conversationId: conversation.id } });
      },
      error: err => {
        this.contactError = err?.error?.code === 'USER_BLOCKED' ? 'BLOCK.CANNOT_CONTACT' : 'MESSAGES.SEND_ERROR';
      }
    });
  }

  addToCart(): void {
    if (!this.product) {
      return;
    }
    if (this.authService.isAuthenticated && !this.currentUserService.userId) {
      this.currentUserService.ensureLoaded();
      return;
    }
    if (this.isOwner()) {
      return;
    }
    this.cartService.addToCart(this.toCartProduct(this.product)).subscribe();
  }

  buyNow(): void {
    if (!this.product) {
      return;
    }
    if (this.authService.isAuthenticated && !this.currentUserService.userId) {
      this.currentUserService.ensureLoaded();
      return;
    }
    if (this.isOwner()) {
      return;
    }
    if (!this.authService.isAuthenticated) {
      this.authDialogService.openLogin().subscribe();
      return;
    }
    this.cartService.addToCart(this.toCartProduct(this.product)).subscribe({
      next: () => {
        this.router.navigate(['/checkout'], {
          queryParams: { items: this.product?.id }
        });
      }
    });
  }

  isOwner(): boolean {
    const userId = this.currentUserService.userId;
    return !!(userId && this.product?.vendorUserId && userId === this.product.vendorUserId);
  }

  private async initMap(): Promise<void> {
    // Leaflet needs the browser's window, so it is loaded on demand and never on the server.
    const L = await loadLeaflet();
    this.destroyMap();

    const container = document.getElementById('listing-map');
    if (!container || this.destroyed) {
      return;
    }

    const lat = this.product?.latitude;
    const lng = this.product?.longitude;
    const hasLocation = typeof lat === 'number' && typeof lng === 'number';
    const fallbackLat = 41.0082;
    const fallbackLng = 28.9784;
    const centerLat = hasLocation ? lat : fallbackLat;
    const centerLng = hasLocation ? lng : fallbackLng;

    this.map = L.map(container, {
      zoomControl: true,
      attributionControl: true
    }).setView([centerLat, centerLng], hasLocation ? 13 : 10);

    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; OpenStreetMap contributors'
    }).addTo(this.map);

    if (hasLocation) {
      L.marker([centerLat, centerLng], { icon: this.createMarkerIcon(L) }).addTo(this.map);
    }

    if (typeof ResizeObserver !== 'undefined') {
      this.mapObserver = new ResizeObserver(() => {
        if (this.map) {
          this.map.invalidateSize();
        }
      });
      this.mapObserver.observe(container);
    }

    setTimeout(() => {
      if (this.map) {
        this.map.invalidateSize();
      }
    }, 300);
  }

  private destroyMap(): void {
    if (this.mapObserver) {
      this.mapObserver.disconnect();
      this.mapObserver = null;
    }
    if (this.map) {
      this.map.remove();
      this.map = null;
    }
  }

  private tryInitMap(): void {
    if (!this.isBrowser || !this.viewReady || !this.product) {
      return;
    }
    requestAnimationFrame(() => void this.initMap());
  }

  private createMarkerIcon(L: typeof Leaflet): Leaflet.Icon {
    return L.icon({
      iconUrl: '/assets/leaflet/marker-icon.png',
      iconRetinaUrl: '/assets/leaflet/marker-icon-2x.png',
      shadowUrl: '/assets/leaflet/marker-shadow.png',
      iconSize: [25, 41],
      iconAnchor: [12, 41],
      shadowSize: [41, 41]
    });
  }

  getImageUrl(url?: string): string {
    return resolveImageUrl(url);
  }

  private toCartProduct(product: ProductDetail): Product {
    return {
      id: product.id,
      name: product.name,
      description: product.description,
      price: product.price,
      currency: product.currency,
      imageUrls: product.imageUrls ?? [],
      categoryName: product.categoryName ?? '',
      inStock: product.active,
      stockQty: product.stockQty ?? undefined,
      vendorUserId: product.vendorUserId ?? null
    };
  }
}

function formatPrice(amount: number, currency: string | null | undefined, lang: string | undefined): string {
  try {
    return new Intl.NumberFormat(lang || 'en', { style: 'currency', currency: currency || 'EUR' }).format(amount);
  } catch {
    return `${amount} ${currency ?? ''}`.trim();
  }
}
