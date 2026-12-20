import { Routes } from '@angular/router';
import {AboutComponent} from "./pages/about/about.component";
import {ContactComponent} from "./pages/contact/contact.component";
import {CategoriesComponent} from "./pages/categories/categories.component";
import {HomeComponent} from "./pages/home/home.component";
import {ProfileComponent} from "./pages/profile/profile.component";
import {ListingsComponent} from "./pages/listings/listings.component";
import {FavoritesComponent} from "./pages/favorites/favorites.component";
import {MessagesComponent} from "./pages/messages/messages.component";
import {authGuard} from "./guard/AuthGuard";
import {ProductDetailComponent} from "./pages/product-detail/product-detail.component";
import {CartComponent} from "./pages/cart/cart.component";
import {CheckoutComponent} from "./pages/checkout/checkout.component";
import {NotificationsComponent} from "./pages/notifications/notifications.component";
import {OrdersComponent} from "./pages/orders/orders.component";
import {OrderDetailComponent} from "./pages/order-detail/order-detail.component";
import {AdminListingsComponent} from "./pages/admin-listings/admin-listings.component";
import {AdminReportsComponent} from "./pages/admin-reports/admin-reports.component";
import {AdminDisputesComponent} from "./pages/admin-disputes/admin-disputes.component";
import {AdminBannersComponent} from "./pages/admin-banners/admin-banners.component";
import {AdminUsersComponent} from "./pages/admin-users/admin-users.component";
import {AdminContactComponent} from "./pages/admin-contact/admin-contact.component";
import {AccountStatusComponent} from "./pages/account-status/account-status.component";
import {LegalComponent} from "./pages/legal/legal.component";
import {WalletComponent} from "./pages/wallet/wallet.component";
import {ShippingLabelComponent} from "./pages/shipping-label/shipping-label.component";
import {SavedSearchesComponent} from "./pages/saved-searches/saved-searches.component";
import {PublicProfileComponent} from "./pages/public-profile/public-profile.component";
import {ListingWizardComponent} from "./pages/listing-wizard/listing-wizard.component";
import {OffersComponent} from "./pages/offers/offers.component";

export const routes: Routes = [
  { path: '', component: HomeComponent },
  { path: 'about', component: AboutComponent },
  { path: 'contact', component: ContactComponent },
  { path: 'categories', component: CategoriesComponent },
  { path: 'profile', component: ProfileComponent, canActivate: [authGuard] },
  { path: 'listings', component: ListingsComponent, canActivate: [authGuard] },
  { path: 'listings/new', component: ListingWizardComponent, canActivate: [authGuard] },
  { path: 'listings/:id/edit', component: ListingWizardComponent, canActivate: [authGuard] },
  { path: 'favorites', component: FavoritesComponent, canActivate: [authGuard] },
  { path: 'saved-searches', component: SavedSearchesComponent, canActivate: [authGuard] },
  { path: 'messages', component: MessagesComponent, canActivate: [authGuard] },
  { path: 'notifications', component: NotificationsComponent, canActivate: [authGuard] },
  { path: 'admin/listings', component: AdminListingsComponent, canActivate: [authGuard] },
  { path: 'admin/reports', component: AdminReportsComponent, canActivate: [authGuard] },
  { path: 'admin/disputes', component: AdminDisputesComponent, canActivate: [authGuard] },
  { path: 'admin/banners', component: AdminBannersComponent, canActivate: [authGuard] },
  { path: 'admin/users', component: AdminUsersComponent, canActivate: [authGuard] },
  { path: 'admin/contact', component: AdminContactComponent, canActivate: [authGuard] },
  { path: 'account-status', component: AccountStatusComponent },
  { path: 'legal/:page', component: LegalComponent },
  { path: 'wallet', component: WalletComponent, canActivate: [authGuard] },
  { path: 'cart', component: CartComponent, canActivate: [authGuard] },
  { path: 'orders', component: OrdersComponent, canActivate: [authGuard] },
  { path: 'offers', component: OffersComponent, canActivate: [authGuard] },
  { path: 'orders/:id/label', component: ShippingLabelComponent, canActivate: [authGuard] },
  { path: 'orders/:id', component: OrderDetailComponent, canActivate: [authGuard] },
  { path: 'checkout', component: CheckoutComponent },
  { path: 'products/:id', component: ProductDetailComponent },
  { path: 'users/:id', component: PublicProfileComponent },
  { path: '**', redirectTo: '' }
];
