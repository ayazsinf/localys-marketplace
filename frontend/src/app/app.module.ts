import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { NgModule } from '@angular/core';
import { HomeComponent } from './pages/home/home.component';
import { ContactComponent } from './pages/contact/contact.component';
import { CategoriesComponent } from './pages/categories/categories.component';
import { CommonModule, NgOptimizedImage } from '@angular/common';
import { RouterModule } from '@angular/router';
import { AboutComponent } from './pages/about/about.component';
import { NavbarComponent } from './components/navbar/navbar.component';
import { SidebarComponent } from './components/sidebar/sidebar.component';
import { ProductCardComponent } from './components/product-card/product-card.component';
import { MatDialogModule } from '@angular/material/dialog';
import { ProductQuickViewComponent } from './components/product-quick-view/product-quick-view.component';
import { ProfileComponent } from './pages/profile/profile.component';
import { ListingsComponent } from './pages/listings/listings.component';
import { FavoritesComponent } from './pages/favorites/favorites.component';
import { MessagesComponent } from './pages/messages/messages.component';
import { ProductDetailComponent } from './pages/product-detail/product-detail.component';
import { TranslateModule } from '@ngx-translate/core';
import { CartComponent } from './pages/cart/cart.component';
import { CheckoutComponent } from './pages/checkout/checkout.component';
import { NotificationsComponent } from './pages/notifications/notifications.component';
import { OrdersComponent } from './pages/orders/orders.component';
import { OrderDetailComponent } from './pages/order-detail/order-detail.component';
import { CurrencyDisplayPipe } from './pipes/currency-display.pipe';
import { CategoryDisplayPipe } from './pipes/category-display.pipe';
import { AdminListingsComponent } from './pages/admin-listings/admin-listings.component';
import { AdminReportsComponent } from './pages/admin-reports/admin-reports.component';
import { AdminDisputesComponent } from './pages/admin-disputes/admin-disputes.component';
import { WalletComponent } from './pages/wallet/wallet.component';
import { ShippingLabelComponent } from './pages/shipping-label/shipping-label.component';
import { RatingFormComponent } from './components/rating-form/rating-form.component';
import { PublicProfileComponent } from './pages/public-profile/public-profile.component';
import { ListingWizardComponent } from './pages/listing-wizard/listing-wizard.component';
import { OffersComponent } from './pages/offers/offers.component';
import { ResetPasswordComponent } from './pages/reset-password/reset-password.component';
import { VerifyEmailComponent } from './pages/verify-email/verify-email.component';
import { VerifyEmailBannerComponent } from './components/verify-email-banner/verify-email-banner.component';
import { SavedSearchesComponent } from './pages/saved-searches/saved-searches.component';
import { AuthDialogComponent } from './components/auth-dialog/auth-dialog.component';
import { HomeCarouselComponent } from './components/home-carousel/home-carousel.component';
import { AdminBannersComponent } from './pages/admin-banners/admin-banners.component';
import { AdminUsersComponent } from './pages/admin-users/admin-users.component';
import { AdminContactComponent } from './pages/admin-contact/admin-contact.component';
import { AccountStatusComponent } from './pages/account-status/account-status.component';
import { LegalComponent } from './pages/legal/legal.component';
import { SiteFooterComponent } from './components/site-footer/site-footer.component';
import { CookieBannerComponent } from './components/cookie-banner/cookie-banner.component';

@NgModule({
  declarations: [
    NavbarComponent,
    SidebarComponent,
    ProductCardComponent,
    HomeCarouselComponent,
    HomeComponent,
    AboutComponent,
    ContactComponent,
    CategoriesComponent,
    ProductQuickViewComponent,
    ProfileComponent,
    ListingsComponent,
    FavoritesComponent,
    MessagesComponent,
    ProductDetailComponent,
    CartComponent,
    CheckoutComponent,
    NotificationsComponent,
    OrdersComponent,
    OrderDetailComponent,
    AdminListingsComponent,
    AdminReportsComponent,
    AdminDisputesComponent,
    AdminBannersComponent,
    AdminUsersComponent,
    AdminContactComponent,
    AccountStatusComponent,
    LegalComponent,
    SiteFooterComponent,
    CookieBannerComponent,
    WalletComponent,
    ShippingLabelComponent,
    SavedSearchesComponent,
    AuthDialogComponent,
    RatingFormComponent,
    PublicProfileComponent,
    ListingWizardComponent,
    OffersComponent,
    ResetPasswordComponent,
    VerifyEmailComponent,
    VerifyEmailBannerComponent,
    CurrencyDisplayPipe,
    CategoryDisplayPipe
  ],
  imports: [
    CommonModule,
    FormsModule,
    RouterModule,
    NgOptimizedImage,
    TranslateModule,
    MatDialogModule,
    ReactiveFormsModule
  ],
  exports: [
    NavbarComponent,
    VerifyEmailBannerComponent,
    SiteFooterComponent,
    CookieBannerComponent,
    SidebarComponent,
    ProductCardComponent,
    HomeComponent,
    AboutComponent,
    ContactComponent,
    CategoriesComponent,
    ProductQuickViewComponent,
    ProfileComponent,
    ListingsComponent,
    FavoritesComponent,
    MessagesComponent,
    ProductDetailComponent,
    CartComponent,
    CheckoutComponent,
    NotificationsComponent,
    OrdersComponent,
    OrderDetailComponent,
    AdminListingsComponent,
    AdminReportsComponent,
    SavedSearchesComponent,
    CurrencyDisplayPipe,
    CategoryDisplayPipe,
    TranslateModule
  ]
})
export class AppModule {}
