import { Component } from '@angular/core';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { environment } from '../../../environments/environment';
import { LEGAL_INFO } from '../../shared/legal-info';

@Component({
  selector: 'app-contact',
  standalone: false,
  templateUrl: './contact.component.html',
  styleUrl: './contact.component.scss',
})
export class ContactComponent {
  readonly legal = LEGAL_INFO;

  form = {
    name: '',
    email: '',
    subject: '',
    message: '',
    /** Honeypot: hidden from people, filled only by bots. */
    website: ''
  };
  isSending = false;
  sent = false;
  errorKey = '';

  constructor(private readonly http: HttpClient) {}

  get canSend(): boolean {
    const { name, email, subject, message } = this.form;
    return !this.isSending && !!name.trim() && /^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email.trim())
      && !!subject.trim() && message.trim().length >= 10;
  }

  send(): void {
    if (!this.canSend) {
      this.errorKey = 'CONTACT.ERROR_INVALID';
      return;
    }
    this.isSending = true;
    this.errorKey = '';
    this.http.post<void>(`${environment.apiUrl}/contact`, this.form).subscribe({
      next: () => {
        this.isSending = false;
        this.sent = true;
        this.form = { name: '', email: '', subject: '', message: '', website: '' };
      },
      error: (err: HttpErrorResponse) => {
        this.isSending = false;
        this.errorKey = err.status === 429
          ? 'CONTACT.ERROR_RATE_LIMIT'
          : err.status === 400 ? 'CONTACT.ERROR_INVALID' : 'CONTACT.ERROR_SEND';
      }
    });
  }
}
