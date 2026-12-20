import {Product} from '../modules/product.model';
import {ItemCondition} from './listing.service';
import {Injectable} from '@angular/core';
import {HttpClient, HttpParams} from "@angular/common/http";
import {Observable} from "rxjs";

export interface ProductDetail {
  id: number;
  name: string;
  description: string;
  price: number;
  country: string;
  currency: string;
  stockQty: number;
  active: boolean;
  sku: string;
  brand: string | null;
  imageUrls: string[];
  categoryId: number | null;
  categoryName: string | null;
  vendorId: number | null;
  vendorUserId: number | null;
  vendorDisplayName: string | null;
  vendorShopName: string | null;
  createdAt: string | null;
  locationText: string | null;
  latitude: number | null;
  longitude: number | null;
  vendorRating: number;
  vendorReviewCount: number;
  condition: string | null;
  handDelivery: boolean;
  shippingAvailable: boolean;
  /** The seller is on vacation: the listing cannot be bought or offered on. */
  sellerAway: boolean;
  sellerAwayMessage: string | null;
  sellerEmailVerified: boolean;
}


export type DeliveryFilter = 'HAND' | 'SHIPPING';

export type ProductSort = 'NEWEST' | 'PRICE_ASC' | 'PRICE_DESC' | 'NAME_ASC';

export interface ProductSearchParams {
  q?: string;
  categoryId?: number | null;
  minPrice?: number | null;
  maxPrice?: number | null;
  sort?: ProductSort;
  page?: number;
  size?: number;
  /** Only this user's listings (public profile). */
  sellerId?: number;
  /** Any of these conditions; sent as a comma-separated list. */
  condition?: ItemCondition[];
  delivery?: DeliveryFilter | null;
  /** Listings within radiusKm of this point. */
  lat?: number | null;
  lng?: number | null;
  radiusKm?: number | null;
}

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Injectable({
  providedIn: 'root'
})
export class ProductService {

  constructor(private http: HttpClient) {
  }

  /** Filtering, sorting and paging are done by the backend. */
  search(params: ProductSearchParams): Observable<PageResponse<Product>> {
    let httpParams = new HttpParams();
    for (const [key, value] of Object.entries(params)) {
      if (value !== null && value !== undefined && value !== '') {
        httpParams = httpParams.set(key, String(value));
      }
    }
    return this.http.get<PageResponse<Product>>('/api/products', { params: httpParams });
  }

  getProductDetail(id: number) {
    return this.http.get<ProductDetail>(`/api/products/${id}`);
  }

  /** Counts a view of the listing page; call it from the browser only. */
  recordView(id: number) {
    return this.http.post<void>(`/api/products/${id}/view`, {});
  }
}
