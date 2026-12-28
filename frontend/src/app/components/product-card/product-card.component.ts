import { Component, Input, OnDestroy, OnInit, output } from '@angular/core';
import { MatDialog } from '@angular/material/dialog';
import { Router } from '@angular/router';
import { Product } from '../../modules/product.model';
import { ProductQuickViewComponent } from '../product-quick-view/product-quick-view.component';
import { CartService } from '../../service/cart.service';
import { resolveImageUrl } from '../../shared/image-url';
import { FavoritesService } from '../../service/favorites.service';
import { CurrentUserService } from '../../service/current-user.service';
import { AuthService } from '../../service/auth.service';
import { AuthDialogService } from '../../service/auth-dialog.service';
import { slugify } from '../../service/seo.service';

const ADDED_FEEDBACK_MS = 1500;

@Component({
  selector: 'app-product-card',
  standalone: false,
  templateUrl: './product-card.component.html',
  styleUrl: './product-card.component.scss',
})
export class ProductCardComponent implements OnInit, OnDestroy {
  @Input() product!: Product;

  add = output<Product>();

  imageFailed = false;
  isAdding = false;
  /** Briefly true after a successful add, to show a check mark. */
  justAdded = false;
  private addedTimer?: ReturnType<typeof setTimeout>;

  constructor(
    private dialog: MatDialog,
    private cartService: CartService,
    private favoritesService: FavoritesService,
    private router: Router,
    private currentUserService: CurrentUserService,
    private authService: AuthService,
    private authDialogService: AuthDialogService
  ) {}

  ngOnInit() {
    if (this.authService.isAuthenticated) {
      this.favoritesService.ensureFavoriteIds();
      this.currentUserService.ensureLoaded();
    }
  }

  addToCart(event?: Event) {
    event?.stopPropagation();
    if (this.authService.isAuthenticated && !this.currentUserService.userId) {
      this.currentUserService.ensureLoaded();
      return;
    }
    if (this.isOwner() || this.isAdding) {
      return;
    }
    this.isAdding = true;
    this.cartService.addToCart(this.product).subscribe({
      next: () => {
        this.isAdding = false;
        this.justAdded = true;
        clearTimeout(this.addedTimer);
        this.addedTimer = setTimeout(() => this.justAdded = false, ADDED_FEEDBACK_MS);
      },
      // The cart service already shows the error next to the cart icon.
      error: () => this.isAdding = false,
      // Not signed in: the login dialog opened and nothing was added.
      complete: () => this.isAdding = false
    });
  }

  ngOnDestroy(): void {
    clearTimeout(this.addedTimer);
  }

  openQuickView(product: Product, event?: Event) {
    event?.stopPropagation();
    this.dialog.open(ProductQuickViewComponent, { data: product });
  }

  isFavorite(): boolean {
    return this.favoritesService.isFavorite(this.product.id);
  }

  toggleFavorite(event: Event) {
    event.stopPropagation();
    if (!this.authService.isAuthenticated) {
      this.authDialogService.openLogin().subscribe(authenticated => {
        if (authenticated) {
          this.favoritesService.ensureFavoriteIds();
        }
      });
      return;
    }
    if (this.authService.isAuthenticated && !this.currentUserService.userId) {
      this.currentUserService.ensureLoaded();
      return;
    }
    if (this.isOwner()) {
      return;
    }
    this.favoritesService.toggleFavorite(this.product.id).subscribe({
      error: () => {}
    });
  }

  /** A real link (with the listing's slug) so search engines can follow it. */
  get detailLink(): (string | number)[] {
    return ['/products', this.product.id, slugify(this.product.name) || 'listing'];
  }

  openDetails() {
    this.router.navigate(this.detailLink);
  }

  imageUrl(): string {
    return this.getImageUrl(this.product.imageUrls?.[0]);
  }

  getImageUrl(url?: string): string {
    return resolveImageUrl(url);
  }

  isOwner(): boolean {
    const currentUserId = this.currentUserService.userId;
    return !!currentUserId && this.product.vendorUserId === currentUserId;
  }
}
