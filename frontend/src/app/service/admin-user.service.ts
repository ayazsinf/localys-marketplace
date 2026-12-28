import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface AdminUser {
  id: number;
  username: string | null;
  email: string | null;
  displayName: string | null;
  role: string | null;
  createdAt: string | null;
  emailVerified: boolean;
  suspendedAt: string | null;
  suspensionReason: string | null;
  deletedAt: string | null;
  activeListings: number;
  reportsReceived: number;
}

export interface AdminUserPage {
  items: AdminUser[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Injectable({ providedIn: 'root' })
export class AdminUserService {
  private readonly baseUrl = `${environment.apiUrl}/admin/users`;

  constructor(private readonly http: HttpClient) {}

  list(query: string, page: number, size = 20): Observable<AdminUserPage> {
    let params = new HttpParams().set('page', page).set('size', size);
    if (query.trim()) {
      params = params.set('q', query.trim());
    }
    return this.http.get<AdminUserPage>(this.baseUrl, { params });
  }

  suspend(id: number, reason: string): Observable<AdminUser> {
    return this.http.post<AdminUser>(`${this.baseUrl}/${id}/suspend`, { reason });
  }

  unsuspend(id: number): Observable<AdminUser> {
    return this.http.post<AdminUser>(`${this.baseUrl}/${id}/unsuspend`, {});
  }
}
