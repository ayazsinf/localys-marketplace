import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export type ContactMessageStatus = 'OPEN' | 'HANDLED' | 'ALL';

export interface ContactMessage {
  id: number;
  name: string;
  email: string;
  subject: string;
  message: string;
  userId: number | null;
  username: string | null;
  createdAt: string;
  handledAt: string | null;
  handledBy: string | null;
}

export interface ContactMessagePage {
  items: ContactMessage[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

@Injectable({ providedIn: 'root' })
export class AdminContactService {
  private readonly baseUrl = `${environment.apiUrl}/admin/contact-messages`;

  constructor(private readonly http: HttpClient) {}

  list(status: ContactMessageStatus, page: number, size = 20): Observable<ContactMessagePage> {
    const params = new HttpParams().set('status', status).set('page', page).set('size', size);
    return this.http.get<ContactMessagePage>(this.baseUrl, { params });
  }

  markHandled(id: number): Observable<ContactMessage> {
    return this.http.post<ContactMessage>(`${this.baseUrl}/${id}/handled`, {});
  }

  reopen(id: number): Observable<ContactMessage> {
    return this.http.post<ContactMessage>(`${this.baseUrl}/${id}/reopen`, {});
  }
}
