import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';

export interface UserAddress {
  id: number;
  type: string | null;
  label: string | null;
  fullName: string | null;
  phone: string | null;
  line1: string | null;
  line2: string | null;
  city: string | null;
  postalCode: string | null;
  country: string | null;
  defaultShipping: boolean;
  defaultBilling: boolean;
}

export interface UserProfile {
  id: number;
  username: string | null;
  email: string | null;
  displayName: string | null;
  phone: string | null;
  role: string | null;
  roles?: string[];
  createdAt: string | null;
  updatedAt: string | null;
  addresses: UserAddress[];
  /** Away: listings hidden and not buyable. */
  vacationMode: boolean;
  vacationMessage: string | null;
}

export const EMAIL_CATEGORIES = ['MESSAGES', 'OFFERS', 'ORDERS', 'LISTINGS', 'ACTIVITY', 'ALERTS'] as const;
export type EmailCategory = typeof EMAIL_CATEGORIES[number];
/** True when the user wants emails of that kind. */
export type EmailPreferences = Record<EmailCategory, boolean>;

export interface UserProfileUpdate {
  displayName: string;
  email: string;
  phone: string;
}

export interface AddressRequest {
  type: string;
  label: string;
  fullName: string;
  phone: string;
  line1: string;
  line2: string;
  city: string;
  postalCode: string;
  country: string;
  defaultShipping: boolean;
  defaultBilling: boolean;
}

@Injectable({ providedIn: 'root' })
export class UserService {
  constructor(private http: HttpClient) {}

  getMe(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${environment.apiUrl}/users/me`);
  }

  updateMe(payload: UserProfileUpdate): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${environment.apiUrl}/users/me`, payload);
  }

  getEmailPreferences(): Observable<EmailPreferences> {
    return this.http.get<EmailPreferences>(`${environment.apiUrl}/users/me/email-preferences`);
  }

  updateEmailPreferences(changes: Partial<EmailPreferences>): Observable<EmailPreferences> {
    return this.http.put<EmailPreferences>(`${environment.apiUrl}/users/me/email-preferences`, changes);
  }

  updateVacation(enabled: boolean, message: string | null): Observable<UserProfile> {
    return this.http.put<UserProfile>(`${environment.apiUrl}/users/me/vacation`, { enabled, message });
  }

  addAddress(payload: AddressRequest): Observable<UserAddress> {
    return this.http.post<UserAddress>(`${environment.apiUrl}/users/me/addresses`, payload);
  }

  updateAddress(id: number, payload: AddressRequest): Observable<UserAddress> {
    return this.http.put<UserAddress>(`${environment.apiUrl}/users/me/addresses/${id}`, payload);
  }

  deleteAddress(id: number): Observable<void> {
    return this.http.delete<void>(`${environment.apiUrl}/users/me/addresses/${id}`);
  }

  /** A JSON file with all the data the platform holds about the user. */
  exportData(): Observable<Blob> {
    return this.http.get(`${environment.apiUrl}/users/me/export`, { responseType: 'blob' });
  }

  /** Closes the account for good. Refused with ACCOUNT_HAS_OPEN_TRANSACTIONS while a sale is in progress. */
  deleteAccount(): Observable<void> {
    return this.http.delete<void>(`${environment.apiUrl}/users/me`);
  }
}
