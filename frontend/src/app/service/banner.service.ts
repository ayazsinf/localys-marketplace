import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface HomeBanner {
  id: number;
  imageUrl: string;
  /** Also the image's alt text. */
  title: string;
  /** A site path ("/products/12") or an http(s) address; null when not clickable. */
  linkUrl: string | null;
  sortOrder: number;
  active: boolean;
  startsAt: string | null;
  endsAt: string | null;
}

export interface HomeBannerRequest {
  title: string;
  linkUrl: string | null;
  sortOrder: number;
  active: boolean;
  startsAt: string | null;
  endsAt: string | null;
}

@Injectable({ providedIn: 'root' })
export class BannerService {
  constructor(private http: HttpClient) {}

  /** Banners visitors see now, in slider order. */
  listLive(): Observable<HomeBanner[]> {
    return this.http.get<HomeBanner[]>(`${environment.apiUrl}/banners`);
  }

  listAll(): Observable<HomeBanner[]> {
    return this.http.get<HomeBanner[]>(`${environment.apiUrl}/admin/banners`);
  }

  create(request: HomeBannerRequest, image: File): Observable<HomeBanner> {
    return this.http.post<HomeBanner>(`${environment.apiUrl}/admin/banners`, this.formData(request, image));
  }

  /** The image is replaced only when a new file is given. */
  update(id: number, request: HomeBannerRequest, image?: File | null): Observable<HomeBanner> {
    return this.http.put<HomeBanner>(`${environment.apiUrl}/admin/banners/${id}`, this.formData(request, image));
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(`${environment.apiUrl}/admin/banners/${id}`);
  }

  private formData(request: HomeBannerRequest, image?: File | null): FormData {
    const form = new FormData();
    form.append('banner', new Blob([JSON.stringify(request)], { type: 'application/json' }));
    if (image) {
      form.append('image', image);
    }
    return form;
  }
}
