import { Component, OnInit } from '@angular/core';
import { Observable } from 'rxjs';
import { AdminContactService, ContactMessage, ContactMessageStatus } from '../../service/admin-contact.service';

@Component({
  selector: 'app-admin-contact',
  templateUrl: './admin-contact.component.html',
  styleUrls: [
    '../admin-listings/admin-listings.component.scss',
    '../admin-users/admin-users.component.scss',
    './admin-contact.component.scss'
  ],
  standalone: false
})
export class AdminContactComponent implements OnInit {
  readonly statusOptions: ContactMessageStatus[] = ['OPEN', 'HANDLED', 'ALL'];
  status: ContactMessageStatus = 'OPEN';
  messages: ContactMessage[] = [];
  page = 0;
  totalPages = 0;
  totalElements = 0;
  isLoading = false;
  errorMessage = '';
  processingId: number | null = null;

  constructor(private readonly adminContactService: AdminContactService) {}

  ngOnInit(): void {
    this.load();
  }

  onStatusChange(status: ContactMessageStatus): void {
    this.status = status;
    this.page = 0;
    this.load();
  }

  goTo(page: number): void {
    if (page < 0 || page >= this.totalPages) {
      return;
    }
    this.page = page;
    this.load();
  }

  replyLink(message: ContactMessage): string {
    return `mailto:${message.email}?subject=${encodeURIComponent('Re: ' + message.subject)}`;
  }

  markHandled(message: ContactMessage): void {
    this.update(message, this.adminContactService.markHandled(message.id));
  }

  reopen(message: ContactMessage): void {
    this.update(message, this.adminContactService.reopen(message.id));
  }

  private update(message: ContactMessage, request: Observable<ContactMessage>): void {
    this.processingId = message.id;
    this.errorMessage = '';
    request.subscribe({
      next: updated => {
        this.processingId = null;
        // In a filtered view the message moves to the other list, so take it out of this one.
        if (this.status === 'ALL') {
          this.messages = this.messages.map(item => (item.id === updated.id ? updated : item));
        } else {
          this.messages = this.messages.filter(item => item.id !== updated.id);
          this.totalElements = Math.max(this.totalElements - 1, 0);
        }
      },
      error: () => {
        this.processingId = null;
        this.errorMessage = 'ADMIN_CONTACT.ERROR_ACTION';
      }
    });
  }

  private load(): void {
    this.isLoading = true;
    this.errorMessage = '';
    this.adminContactService.list(this.status, this.page).subscribe({
      next: result => {
        this.messages = result.items;
        this.totalPages = result.totalPages;
        this.totalElements = result.totalElements;
        this.isLoading = false;
      },
      error: () => {
        this.errorMessage = 'ADMIN_CONTACT.ERROR_LOAD';
        this.isLoading = false;
      }
    });
  }
}
